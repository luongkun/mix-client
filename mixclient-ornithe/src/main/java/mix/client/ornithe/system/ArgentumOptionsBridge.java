package mix.client.ornithe.system;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Function;

import mix.client.ornithe.MixClientOrnithe;
import mix.client.ornithe.MixLite;
import net.minecraft.client.Minecraft;

/**
 * Reflection bridge into Celeritas / Argentum's {@code OptionPageConstructionEvent}:
 * appends OneClient-style {@code View Bobbing} and {@code Dynamic FOV} toggles directly
 * into Video Settings -&gt; Argentum -&gt; General with zero compile-time dependency.
 */
public final class ArgentumOptionsBridge {

    private static boolean registered;

    private ArgentumOptionsBridge() {
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        try {
            ClassLoader cl = ArgentumOptionsBridge.class.getClassLoader();
            Class<?> eventCls = Class.forName("org.taumc.celeritas.api.OptionPageConstructionEvent", false, cl);
            Class<?> handlerCls = Class.forName("org.taumc.celeritas.api.eventbus.EventHandlerRegistrar$Handler", false, cl);
            Field busField = eventCls.getField("BUS");
            Object bus = busField.get(null);
            Method addListener = bus.getClass().getMethod("addListener", handlerCls);

            Object proxy = Proxy.newProxyInstance(cl, new Class<?>[] { handlerCls }, (p, m, args) -> {
                String name = m.getName();
                if ("hashCode".equals(name)) return System.identityHashCode(p);
                if ("equals".equals(name)) return args != null && args.length == 1 && p == args[0];
                if ("toString".equals(name)) return "MixClientOptionPageListener";
                if ("acceptEvent".equals(name) && args != null && args.length == 1) {
                    onPageConstruct(cl, args[0]);
                }
                return null;
            });
            addListener.invoke(bus, proxy);
            MixClientOrnithe.LOGGER.info("[MixClient] Registered Argentum General options (View Bobbing + Dynamic FOV)");
        } catch (Throwable ignored) {
            // Argentum not present or incompatible API; fail silently
        }
    }

    private static void onPageConstruct(ClassLoader cl, Object event) {
        try {
            Object id = event.getClass().getMethod("getId").invoke(event);
            String idStr = id != null ? id.toString().toLowerCase(Locale.ROOT) : "";
            if (!idStr.contains("general")) return;

            Class<?> groupCls = Class.forName("org.taumc.celeritas.api.options.structure.OptionGroup", false, cl);
            Class<?> optCls = Class.forName("org.taumc.celeritas.api.options.structure.Option", false, cl);
            Class<?> optImplCls = Class.forName("org.taumc.celeritas.api.options.structure.OptionImpl", false, cl);
            Class<?> storageCls = Class.forName("org.taumc.celeritas.api.options.structure.OptionStorage", false, cl);
            Class<?> textCls = Class.forName("org.embeddedt.embeddium.impl.gui.framework.TextComponent", false, cl);
            Class<?> tickBoxCls = Class.forName("org.taumc.celeritas.api.options.control.TickBoxControl", false, cl);

            Object storage = Proxy.newProxyInstance(cl, new Class<?>[] { storageCls }, (p, m, args) -> {
                String name = m.getName();
                if ("hashCode".equals(name)) return System.identityHashCode(p);
                if ("equals".equals(name)) return args != null && args.length == 1 && p == args[0];
                if ("toString".equals(name)) return "MixClientOptionStorage";
                if ("getData".equals(name)) return Minecraft.getMinecraft();
                if ("save".equals(name)) {
                    Minecraft mc = Minecraft.getMinecraft();
                    if (mc != null && mc.gameSettings != null) mc.gameSettings.saveOptions();
                    MixLite.get().saveConfig();
                }
                return null;
            });

            Object viewBobbingOpt = buildToggle(optImplCls, storageCls, textCls, tickBoxCls, storage,
                    "View Bobbing",
                    "Enables or disables camera bobbing while walking.",
                    (mcObj, val) -> {
                        Minecraft mc = (Minecraft) mcObj;
                        if (mc != null && mc.gameSettings != null) mc.gameSettings.viewBobbing = val;
                    },
                    mcObj -> {
                        Minecraft mc = (Minecraft) mcObj;
                        return mc != null && mc.gameSettings != null && mc.gameSettings.viewBobbing;
                    });

            Object dynamicFovOpt = buildToggle(optImplCls, storageCls, textCls, tickBoxCls, storage,
                    "Dynamic FOV",
                    "Enables or disables sprint and speed-potion FOV changes.",
                    (mcObj, val) -> MixLite.get().setDynamicFov(val),
                    mcObj -> MixLite.get().dynamicFov());

            Object groupBuilder = groupCls.getMethod("createBuilder").invoke(null);
            Method addOpt = groupBuilder.getClass().getMethod("add", optCls);
            addOpt.invoke(groupBuilder, viewBobbingOpt);
            addOpt.invoke(groupBuilder, dynamicFovOpt);
            Object group = groupBuilder.getClass().getMethod("build").invoke(groupBuilder);

            event.getClass().getMethod("addGroup", groupCls).invoke(event, group);
        } catch (Throwable err) {
            MixClientOrnithe.LOGGER.warn("[MixClient] Failed to append Argentum General options: {}", err.getMessage());
        }
    }

    private static Object buildToggle(Class<?> optImplCls, Class<?> storageCls, Class<?> textCls,
                                      Class<?> tickBoxCls, Object storage, String name, String tooltip,
                                      BiConsumer<Object, Boolean> setter, Function<Object, Boolean> getter) throws Exception {
        Method createBuilder = optImplCls.getMethod("createBuilder", Class.class, storageCls);
        Object builder = createBuilder.invoke(null, Boolean.class, storage);
        Method literal = textCls.getMethod("literal", String.class);

        builder.getClass().getMethod("setName", textCls).invoke(builder, literal.invoke(null, name));
        builder.getClass().getMethod("setTooltip", textCls).invoke(builder, literal.invoke(null, tooltip));
        builder.getClass().getMethod("setBinding", BiConsumer.class, Function.class).invoke(builder, setter, getter);

        Constructor<?> tickCtor = tickBoxCls.getConstructor(Class.forName("org.taumc.celeritas.api.options.structure.Option", false, optImplCls.getClassLoader()));
        Function<Object, Object> ctrlFactory = opt -> {
            try {
                return tickCtor.newInstance(opt);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        };
        builder.getClass().getMethod("setControl", Function.class).invoke(builder, ctrlFactory);
        return builder.getClass().getMethod("build").invoke(builder);
    }
}
