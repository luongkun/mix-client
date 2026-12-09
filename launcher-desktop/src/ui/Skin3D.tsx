import { useEffect, useRef, useState } from 'react';
/* Must be skinview3d's own three copy (nested 0.156): meshes/materials from
   the root three (0.187) are silently not drawn by skinview3d's renderer. */
import * as THREE from '../../node_modules/skinview3d/node_modules/three/build/three.module.js';
import SkinPreview from '../SkinPreview.jsx';

/* skinview3d wrapper: real 3D, idle animation, optional spin. If WebGL is not
   available it falls back to the flat canvas renderer. Cape frames cycle at
   the in-game frame rate; wings rebuild the game's dragon render path
   (procedural Canelex segments), with textured gradient quads as fallback
   when the dragon texture is unavailable. */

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
  const zoomRef = useRef(zoom);
  const [failed, setFailed] = useState(false);
  const [viewerReady, setViewerReady] = useState(false);

  skinRef.current = skin;
  capeRef.current = cape;
  slimRef.current = slim;
  spinRef.current = spin;
  zoomRef.current = zoom;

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
        viewer.zoom = zoomRef.current;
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
  }, [width, height]);

  /* Zoom is a viewer property: changing it (e.g. zooming out for dragon
     wings) must not recreate the whole SkinViewer and reload the skin. */
  useEffect(() => {
    if (viewerRef.current) {
      viewerRef.current.zoom = zoom;
    }
  }, [zoom]);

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

  /* Wings: dragon path mirrors the game's Canelex segments; the tex
     fallback draws two textured quads flapping around Y. */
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
      /* The skin group sits at y=8 on playerObject, and its origin is the top
         of the torso (shoulders). The in-game attach is 0.14 blocks (2.24 px)
         below the shoulders and 0.20 blocks (3.2 px) behind the torso center;
         the 8x12x4 body ends at z=2 px, so the wings sit just behind it. */
      group.position.set(0, 8 - 2.24, -3.2);
      const scaleGroup = new THREE.Group();
      scaleGroup.scale.setScalar(0.88);
      group.add(scaleGroup);
      const { wing: wingPivot, tip } = buildDragonWing(wing.texture, wing.accent1 ?? '#9B5DE5');
      /* The mirror scale has to wrap the whole wing: scaling the wing itself
         would keep its root on the same shoulder and hide one wing in the body. */
      const mirror = new THREE.Group();
      mirror.name = 'dragon-mirror';
      mirror.scale.x = -1;
      const mirrorWing = wingPivot.clone(true);
      mirror.add(mirrorWing);
      scaleGroup.add(wingPivot, mirror);
      const tips: THREE.Object3D[] = [tip, mirrorWing.children.find((c) => c.name === 'dragon-tip') ?? mirrorWing];
      tick = (t) => {
        const phase = t * 0.85 * Math.PI * 2;
        const rx = -THREE.MathUtils.degToRad(80) - Math.cos(phase) * 0.20;
        const ry = THREE.MathUtils.degToRad(20) + Math.sin(phase) * 0.40;
        const rz = THREE.MathUtils.degToRad(20);
        for (const pivot of [wingPivot, mirrorWing]) {
          /* Minecraft applies Z, then Y, then X, so the matrix is
             Rx(a) * Ry(b) * Rz(c). three's 'XYZ' order builds the same product.
             The +Y-up / +Z-front preview is the game space flipped in Y and Z,
             which keeps Rx and negates the Y and Z angles. */
          pivot.rotation.order = 'XYZ';
          pivot.rotation.set(rx, -ry, -rz);
        }
        const tipRz = (Math.sin(phase + 2.0) + 0.5) * 0.75;
        for (const tipGroup of tips) tipGroup.rotation.z = tipRz;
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
