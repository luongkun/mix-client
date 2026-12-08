import { useEffect, useRef, useState } from 'react';
/* Must be skinview3d's own three copy (nested 0.156): meshes/materials from
   the root three (0.187) are silently not drawn by skinview3d's renderer. */
import * as THREE from '../../node_modules/skinview3d/node_modules/three/build/three.module.js';
import SkinPreview from '../SkinPreview.jsx';

/* skinview3d wrapper: real 3D, idle animation, optional spin. If WebGL is not
   available it falls back to the flat canvas renderer. Cape frames cycle at
   the in-game frame rate; wings rebuild the game's three render paths
   (textured flapping quads, Blockbench item models, procedural dragon). */

type Wing = {
  kind?: string;
  texture?: string | null;
  model?: string | null;
  accent1?: string;
  accent2?: string;
  flap?: number;
  axis?: 'x' | 'y';
  id?: string;
};

type Props = {
  skin: string | null;
  cape?: string | null;
  capeFrames?: string[] | null;
  capeFrameMs?: number | null;
  wing?: Wing | null;
  /* Face the model away from the camera (back three-quarter view) so capes
     and wings are visible while their pickers are open. */
  backView?: boolean;
  slim?: boolean;
  spin?: boolean;
  width?: number;
  height?: number;
  zoom?: number;
  className?: string;
};

/* --- Blockbench item model -> three geometry -------------------------------
   Ports BlockbenchJsonModel's flat element list: per-face quads in item
   pixel space (Y up), UVs on a 16x16 grid, optional per-element rotation
   baked around its origin. Texture flipY=false to match the Java GL path. */
function buildBlockbenchWing(modelJson: string, textureUrl: string) {
  const root = JSON.parse(modelJson);
  const positions: number[] = [];
  const uvs: number[] = [];
  const colors: number[] = [];
  const indices: number[] = [];
  let vi = 0;
  const shade: Record<string, number> = { up: 1, down: 0.68, north: 0.92, south: 0.92, east: 0.8, west: 0.8 };
  const quad = (pts: [number, number, number][], rect: [number, number, number, number], steps: number, shadeVal: number) => {
    const [u1, v1, u2, v2] = rect;
    const us = [u1, u1, u2, u2];
    const vs = [v1, v2, v2, v1];
    for (let i = 0; i < 4; i += 1) {
      const s = (i + steps) & 3;
      positions.push(...pts[i]);
      uvs.push(us[s] / 16, vs[s] / 16);
      colors.push(shadeVal, shadeVal, shadeVal);
    }
    indices.push(vi, vi + 1, vi + 2, vi, vi + 2, vi + 3);
    vi += 4;
  };
  for (const el of root.elements ?? []) {
    const [x1, y1, z1] = el.from;
    const [x2, y2, z2] = el.to;
    let rot: ((p: [number, number, number]) => [number, number, number]) | null = null;
    if (el.rotation && Math.abs(el.rotation.angle) > 0.001) {
      const axis = el.rotation.axis === 'x' ? new THREE.Vector3(1, 0, 0)
        : el.rotation.axis === 'z' ? new THREE.Vector3(0, 0, 1) : new THREE.Vector3(0, 1, 0);
      const origin = el.rotation.origin ?? [0, 0, 0];
      const angle = THREE.MathUtils.degToRad(el.rotation.angle);
      rot = (p) => {
        const v = new THREE.Vector3(p[0] - origin[0], p[1] - origin[1], p[2] - origin[2]).applyAxisAngle(axis, angle);
        return [v.x + origin[0], v.y + origin[1], v.z + origin[2]];
      };
    }
    const P = (p: [number, number, number]) => (rot ? rot(p) : p);
    const faces = el.faces ?? {};
    const faceUv = (key: string): [number, number, number, number] => {
      if (faces[key]?.uv) return faces[key].uv;
      if (key === 'north' || key === 'south') return [x1, 16 - y2, x2, 16 - y1];
      if (key === 'east' || key === 'west') return [z1, 16 - y2, z2, 16 - y1];
      return [x1, z1, x2, z2];
    };
    const add = (key: string, pts: [number, number, number][]) => {
      if (!faces[key]) return;
      const steps = (((faces[key].rotation ?? 0) / 90) % 4 + 4) % 4;
      quad(pts.map(P), faceUv(key), steps, shade[key] ?? 1);
    };
    add('north', [[x2, y2, z1], [x2, y1, z1], [x1, y1, z1], [x1, y2, z1]]);
    add('south', [[x1, y2, z2], [x1, y1, z2], [x2, y1, z2], [x2, y2, z2]]);
    add('west', [[x1, y2, z1], [x1, y1, z1], [x1, y1, z2], [x1, y2, z2]]);
    add('east', [[x2, y2, z2], [x2, y1, z2], [x2, y1, z1], [x2, y2, z1]]);
    add('up', [[x1, y2, z1], [x1, y2, z2], [x2, y2, z2], [x2, y2, z1]]);
    add('down', [[x1, y1, z2], [x1, y1, z1], [x2, y1, z1], [x2, y1, z2]]);
  }
  const geometry = new THREE.BufferGeometry();
  geometry.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
  geometry.setAttribute('uv', new THREE.Float32BufferAttribute(uvs, 2));
  geometry.setAttribute('color', new THREE.Float32BufferAttribute(colors, 3));
  geometry.setIndex(indices);
  const texture = new THREE.TextureLoader().load(textureUrl);
  texture.flipY = false;
  texture.magFilter = THREE.NearestFilter;
  texture.colorSpace = THREE.SRGBColorSpace;
  const material = new THREE.MeshBasicMaterial({
    map: texture, vertexColors: true, transparent: true, alphaTest: 0.05, side: THREE.DoubleSide
  });
  const mesh = new THREE.Mesh(geometry, material);
  mesh.renderOrder = 2;
  return mesh;
}

/* --- Canelex dragon wings --------------------------------------------------
   Port of CanelexDragonWingsModel: bone+skin boxes per wing segment, tip
   segment lagging the flap, whole model tinted with the primary color.
   Minecraft box UV layout on a 30x30 texture grid (image is 300x300). */
function setBoxUVs(geometry: THREE.BufferGeometry, u: number, v: number, w: number, h: number, d: number) {
  const T = 30;
  const face = (x1: number, y1: number, x2: number, y2: number) => [
    new THREE.Vector2(x1 / T, 1 - y2 / T), new THREE.Vector2(x2 / T, 1 - y2 / T),
    new THREE.Vector2(x2 / T, 1 - y1 / T), new THREE.Vector2(x1 / T, 1 - y1 / T)
  ];
  const top = face(u + d, v, u + w + d, v + d);
  const bottom = face(u + w + d, v, u + w * 2 + d, v + d);
  const left = face(u, v + d, u + d, v + d + h);
  const front = face(u + d, v + d, u + w + d, v + d + h);
  const right = face(u + w + d, v + d, u + w + d * 2, v + d + h);
  const back = face(u + w + d * 2, v + d, u + w * 2 + d * 2, v + d + h);
  const order = [
    [right[3], right[2], right[0], right[1]], [left[3], left[2], left[0], left[1]],
    [top[3], top[2], top[0], top[1]], [bottom[0], bottom[1], bottom[3], bottom[2]],
    [front[3], front[2], front[0], front[1]], [back[3], back[2], back[0], back[1]]
  ];
  const flat: number[] = [];
  for (const faceVerts of order) for (const vert of faceVerts) flat.push(vert.x, vert.y);
  (geometry.attributes.uv as THREE.BufferAttribute).set(new Float32Array(flat));
  geometry.attributes.uv.needsUpdate = true;
}

function buildDragonWing(textureUrl: string, tint: string) {
  const texture = new THREE.TextureLoader().load(textureUrl);
  texture.magFilter = THREE.NearestFilter;
  texture.colorSpace = THREE.SRGBColorSpace;
  const material = new THREE.MeshBasicMaterial({
    map: texture, color: new THREE.Color(tint), transparent: true, alphaTest: 0.05, side: THREE.DoubleSide
  });
  const box = (w: number, h: number, d: number, u: number, v: number) => {
    const geometry = new THREE.BoxGeometry(w, h, d);
    setBoxUVs(geometry, u, v, w, h, d);
    return geometry;
  };
  const skinPlane = (u: number, v: number) => {
    const geometry = new THREE.PlaneGeometry(10, 10);
    geometry.rotateX(-Math.PI / 2);
    const uv = geometry.attributes.uv as THREE.BufferAttribute;
    for (let i = 0; i < uv.count; i += 1) {
      uv.setXY(i, (u + 10 + uv.getX(i) * 10) / 30, 1 - (v + uv.getY(i) * 10) / 30);
    }
    return geometry;
  };
  const segment = (boneGeo: THREE.BufferGeometry, skinGeo: THREE.BufferGeometry) => {
    const group = new THREE.Group();
    const bone = new THREE.Mesh(boneGeo, material);
    bone.position.set(-5, 0, 0);
    const skin = new THREE.Mesh(skinGeo, material);
    skin.position.set(-5, 0, -5.5);
    group.add(bone, skin);
    return group;
  };
  const wing = new THREE.Group();
  wing.name = 'dragon-wing';
  wing.position.set(-2, 0, 0);
  const main = segment(box(10, 2, 2, 0, 0), skinPlane(-10, 8));
  const tip = new THREE.Group();
  tip.name = 'dragon-tip';
  tip.position.set(-10, 0, 0);
  const tipSeg = segment(box(10, 1, 1, 0, 5), skinPlane(-10, 18));
  tip.add(tipSeg);
  wing.add(main, tip);
  const meshes: THREE.Mesh[] = [];
  wing.traverse((obj) => { if (obj instanceof THREE.Mesh) meshes.push(obj); });
  return { wing, tip, meshes };
}

export default function Skin3D({ skin, cape = null, capeFrames = null, capeFrameMs = null, wing = null, backView = false, slim = false, spin = true, width = 320, height = 420, zoom = 0.82, className = '' }: Props) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const viewerRef = useRef(null);
  const skinRef = useRef(skin);
  const capeRef = useRef(cape);
  const slimRef = useRef(slim);
  const spinRef = useRef(spin);
  const [failed, setFailed] = useState(false);
  const [viewerReady, setViewerReady] = useState(false);

  skinRef.current = skin;
  capeRef.current = cape;
  slimRef.current = slim;
  spinRef.current = spin;

  useEffect(() => {
    let disposed = false;
    let viewer = null;

    import('skinview3d').then(({ IdleAnimation, SkinViewer }) => {
      if (disposed || !canvasRef.current) {
        return;
      }
      try {
        viewer = new SkinViewer({ canvas: canvasRef.current, width, height });
        viewer.autoRotate = spinRef.current;
        viewer.autoRotateSpeed = 0.6;
        viewer.zoom = zoom;
        viewer.controls.enableZoom = false;
        viewer.controls.enablePan = false;
        viewer.animation = new IdleAnimation();
        viewerRef.current = viewer;
        if (!disposed) setViewerReady(true);
        if (skinRef.current) {
          viewer.loadSkin(skinRef.current, { model: slimRef.current ? 'slim' : 'classic' })
            .catch(() => {
              if (!disposed) setFailed(true);
            });
        }
        if (capeRef.current) {
          viewer.loadCape(capeRef.current).catch(() => {});
        }
      } catch {
        setFailed(true);
      }
    }).catch(() => {
      if (!disposed) setFailed(true);
    });

    return () => {
      disposed = true;
      try {
        viewer?.dispose();
      } catch {
        /* the GL context may already be gone */
      }
      if (viewerRef.current === viewer) {
        viewerRef.current = null;
      }
    };
  }, [width, height, zoom]);

  useEffect(() => {
    const viewer = viewerRef.current;
    if (!viewer || !skin) {
      return;
    }
    viewer.loadSkin(skin, { model: slim ? 'slim' : 'classic' }).catch(() => setFailed(true));
  }, [skin, slim, viewerReady]);

  /* Static cape. Animated capes own the cape slot through the frames effect
     below, so this stays out of their way. */
  useEffect(() => {
    const viewer = viewerRef.current;
    if (!viewer || failed || capeFrames?.length) {
      return;
    }
    if (cape) viewer.loadCape(cape).catch(() => {});
    else viewer.loadCape(null);
  }, [cape, capeFrames, failed, viewerReady]);

  /* Animated cape: cycle frames at the game's own frame duration. */
  useEffect(() => {
    const viewer = viewerRef.current;
    if (!viewer || failed || !capeFrames?.length) {
      return undefined;
    }
    let frame = 0;
    viewer.loadCape(capeFrames[0]).catch(() => {});
    if (capeFrames.length === 1) {
      return undefined;
    }
    const timer = setInterval(() => {
      frame = (frame + 1) % capeFrames.length;
      viewer.loadCape(capeFrames[frame]).catch(() => {});
    }, Math.max(16, capeFrameMs ?? 90));
    return () => clearInterval(timer);
  }, [capeFrames, capeFrameMs, failed, viewerReady]);

  /* Wings, three render paths mirroring the game:
     tex:    textured quads swept back, flapping around Y;
     model:  real Blockbench geometry, swaying around X;
     dragon: Canelex bone+skin segments with lagging tips. */
  useEffect(() => {
    const viewer = viewerRef.current;
    if (!viewer || failed || !wing) {
      return undefined;
    }
    /* skinview3d's model root (pixel units, origin near the hips):
       playerObject -> skin group. Wings attach to playerObject so they
       follow the idle rotation with the body. */
    const model = viewer.playerObject ?? viewer.playerWrapper;
    if (!model) {
      return undefined;
    }

    const group = new THREE.Group();
    group.name = 'mix-wings';
    const disposables: { dispose: () => void }[] = [];
    let tick: ((t: number) => void) | null = null;

    if (wing.kind === 'dragon' && wing.texture) {
      group.position.set(0, 5.76, -2.56);
      const scaleGroup = new THREE.Group();
      scaleGroup.scale.setScalar(0.88);
      group.add(scaleGroup);
      const { wing: wingPivot, tip } = buildDragonWing(wing.texture, wing.accent1 ?? '#9B5DE5');
      const mirror = wingPivot.clone(true);
      mirror.scale.x = -1;
      scaleGroup.add(wingPivot, mirror);
      const tips: THREE.Object3D[] = [tip, mirror.children.find((c) => c.name === 'dragon-tip') ?? tip];
      tick = (t) => {
        const phase = t * 0.85 * Math.PI * 2;
        const rx = -THREE.MathUtils.degToRad(80) - Math.cos(phase) * 0.20;
        const ry = THREE.MathUtils.degToRad(20) + Math.sin(phase) * 0.40;
        const rz = THREE.MathUtils.degToRad(20);
        for (const pivot of [wingPivot, mirror]) {
          pivot.rotation.order = 'XYZ';
          pivot.rotation.set(rx, -ry, -rz);
        }
        const tipRz = (Math.sin(phase + 2.0) + 0.5) * 0.75;
        for (const tipGroup of tips) tipGroup.rotation.z = tipRz;
      };
    } else if (wing.kind === 'model' && wing.model && wing.texture) {
      const butterfly = wing.id?.startsWith('butterfly_wings') ?? false;
      const attach = new THREE.Group();
      attach.position.set(0, butterfly ? 8 - 5.76 : 8 - 5.44, butterfly ? -2.32 : -5.2);
      const flipX = new THREE.Group();
      flipX.rotation.x = Math.PI;
      attach.add(flipX);
      let swayGroup = flipX;
      if (butterfly) {
        const flipY = new THREE.Group();
        flipY.rotation.y = Math.PI;
        flipX.add(flipY);
        swayGroup = flipY;
      }
      const sway = new THREE.Group();
      swayGroup.add(sway);
      const scaled = new THREE.Group();
      scaled.scale.setScalar(butterfly ? 0.68 : 0.86);
      sway.add(scaled);
      const mesh = buildBlockbenchWing(wing.model, wing.texture);
      mesh.position.set(-8, -8, -8);
      scaled.add(mesh);
      group.add(attach);
      disposables.push(mesh.geometry, mesh.material as THREE.Material);
      const sign = butterfly ? -1 : 1;
      tick = (t) => {
        sway.rotation.x = sign * Math.sin(t * 3.0) * THREE.MathUtils.degToRad(wing.flap ?? 6);
      };
    } else {
      /* tex: wings (and texture-less fallback): two quads pivoted at their
         inner edge on the upper back, swept outward like the game. */
      group.position.set(0, 5, -2.6);
      const gradientTexture = () => {
        const canvas = document.createElement('canvas');
        canvas.width = 128;
        canvas.height = 128;
        const ctx = canvas.getContext('2d');
        if (!ctx) return null;
        const gradient = ctx.createLinearGradient(0, 0, 128, 128);
        gradient.addColorStop(0, wing.accent1 ?? '#888888');
        gradient.addColorStop(1, wing.accent2 ?? '#555555');
        ctx.fillStyle = gradient;
        ctx.fillRect(0, 0, 128, 128);
        const texture = new THREE.CanvasTexture(canvas);
        texture.colorSpace = THREE.SRGBColorSpace;
        return texture;
      };
      const makeWing = (side: 1 | -1) => {
        let geometry: THREE.BufferGeometry;
        let map: THREE.Texture | null;
        if (wing.texture) {
          map = new THREE.TextureLoader().load(wing.texture);
          map.colorSpace = THREE.SRGBColorSpace;
          geometry = new THREE.PlaneGeometry(15, 15);
          geometry.translate(7.5, 0, 0);
        } else {
          const shape = new THREE.Shape();
          shape.moveTo(0, 3);
          shape.bezierCurveTo(6, 6, 12, 5, 15, 0);
          shape.bezierCurveTo(12, -3, 7, -7, 0, -8);
          shape.lineTo(0, 3);
          geometry = new THREE.ShapeGeometry(shape, 16);
          geometry.computeBoundingBox();
          const bounds = geometry.boundingBox!;
          const uv = geometry.attributes.uv as THREE.BufferAttribute;
          const pos = geometry.attributes.position as THREE.BufferAttribute;
          for (let i = 0; i < uv.count; i += 1) {
            uv.setXY(i,
              (pos.getX(i) - bounds.min.x) / (bounds.max.x - bounds.min.x),
              (pos.getY(i) - bounds.min.y) / (bounds.max.y - bounds.min.y));
          }
          map = gradientTexture();
        }
        const material = new THREE.MeshBasicMaterial({
          map: map ?? undefined, transparent: true, alphaTest: 0.08, side: THREE.DoubleSide, depthWrite: false
        });
        disposables.push(geometry, material);
        if (map) disposables.push(map);
        const mesh = new THREE.Mesh(geometry, material);
        mesh.position.x = side;
        if (side < 0) mesh.scale.x = -1;
        mesh.renderOrder = 2;
        return mesh;
      };
      group.add(makeWing(1), makeWing(-1));
      tick = (t) => {
        const right = group.children[0];
        const left = group.children[1];
        if (wing.axis === 'x') {
          const sway = Math.sin(t * 3.0) * THREE.MathUtils.degToRad(wing.flap ?? 6);
          right.rotation.set(sway, 0.45, 0);
          left.rotation.set(sway, -0.45, 0);
        } else {
          const sweep = THREE.MathUtils.degToRad(26)
            + Math.sin(t * 3.4) * THREE.MathUtils.degToRad(wing.flap ?? 9);
          right.rotation.set(0, sweep, 0);
          left.rotation.set(0, -sweep, 0);
        }
      };
    }

    model.add(group);

    let raf = 0;
    const clock = new THREE.Clock();
    const loop = () => {
      tick?.(clock.getElapsedTime());
      raf = requestAnimationFrame(loop);
    };
    if (tick) loop();

    return () => {
      cancelAnimationFrame(raf);
      model.remove(group);
      const geometries = new Set<THREE.BufferGeometry>();
      const materials = new Set<THREE.Material>();
      const textures = new Set<THREE.Texture>();
      group.traverse((obj) => {
        if (obj instanceof THREE.Mesh) {
          geometries.add(obj.geometry);
          const material = obj.material as THREE.MeshBasicMaterial;
          materials.add(material);
          if (material.map) textures.add(material.map);
        }
      });
      for (const item of disposables) item.dispose();
      geometries.forEach((item) => item.dispose());
      materials.forEach((item) => item.dispose());
      textures.forEach((item) => item.dispose());
    };
  }, [wing, failed, viewerReady]);

  useEffect(() => {
    if (viewerRef.current) {
      viewerRef.current.autoRotate = spin;
    }
  }, [spin]);

  /* Front/back three-quarter yaw by context, like OneLauncher's wardrobe:
     back while a cape/wings picker is open so the item is actually visible,
     front three-quarter otherwise. The Rotate toggle still wins afterwards
     because the spin effect above re-enables autoRotate when flipped. */
  useEffect(() => {
    const viewer = viewerRef.current;
    if (!viewer || !viewerReady) {
      return;
    }
    if (backView) {
      viewer.autoRotate = false;
      viewer.playerWrapper.rotation.y = Math.PI - 0.45;
    } else {
      viewer.autoRotate = spinRef.current;
      viewer.playerWrapper.rotation.y = 0.45;
    }
  }, [backView, viewerReady]);

  if (failed) {
    return <SkinPreview skin={skin} slimModel={slim} scale={Math.max(6, Math.round(height / 34))} />;
  }
  return <canvas ref={canvasRef} style={{ width, height }} className={`max-w-full ${className}`} aria-label="Skin preview" />;
}
