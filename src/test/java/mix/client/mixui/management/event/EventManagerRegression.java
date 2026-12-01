package mix.client.mixui.management.event;

public final class EventManagerRegression {
    private static int checks;

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) {
        EventManager manager = new EventManager();
        Listener first = new Listener();
        Listener second = new Listener();

        manager.register(first);
        manager.register(first);
        check("re-registering a listener is idempotent", manager.get(FirstEvent.class).size() == 2);
        check("non-event parameters are ignored", manager.get((Class) String.class) == null);

        manager.register(second);
        manager.unregister(first);
        check("unregister removes every adjacent handler", manager.get(FirstEvent.class).size() == 2);
        for (Data data : manager.get(FirstEvent.class)) {
            check("unregister preserves the other listener", data.source == second);
        }
        manager.unregister(second);
        check("empty event lists are removed", manager.get(FirstEvent.class) == null && manager.get(SecondEvent.class) == null);

        manager.register(first, FirstEvent.class);
        check("filtered registration includes the requested event", manager.get(FirstEvent.class) != null
                && manager.get(FirstEvent.class).size() == 2);
        check("filtered registration excludes other events", manager.get(SecondEvent.class) == null);
        manager.register(first, SecondEvent.class);
        manager.unregister(first, FirstEvent.class);
        check("filtered unregister removes all matching handlers", manager.get(FirstEvent.class) == null);
        check("filtered unregister leaves other events registered", manager.get(SecondEvent.class).size() == 1);

        manager.cleanMap(false);
        check("clearing a nonempty map succeeds", manager.get(SecondEvent.class) == null);
        System.out.println("EVENT REGRESSION OK: " + checks + " checks");
    }

    private static void check(String name, boolean passed) {
        if (!passed) {
            throw new AssertionError(name);
        }
        checks++;
        System.out.println("  ok " + name);
    }

    private static final class FirstEvent extends Event { }
    private static final class SecondEvent extends Event { }

    private static final class Listener {
        @EventTarget
        private void first(FirstEvent event) { }

        @EventTarget
        private void another(FirstEvent event) { }

        @EventTarget
        private void second(SecondEvent event) { }

        @EventTarget
        private void invalid(String value) { }
    }
}
