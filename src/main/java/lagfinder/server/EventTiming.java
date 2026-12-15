package lagfinder.server;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.ASMEventHandler;
import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.ListenerList;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventListener;

import lagfinder.LagFinder;
import lagfinder.core.Category;
import lagfinder.core.ProfileSession;
import lagfinder.core.ScanMode;

public final class EventTiming {

    private static Field allLists, lists, registrations;
    private static VarHandle listenerCache;
    private static int busId;
    private static boolean broken;
    private static final EnumSet<ScanMode> active = EnumSet.noneOf(ScanMode.class);

    private static final Map<Object, Wrapped> wrapped = new IdentityHashMap<>();
    private static final Map<IEventListener, Timed> timers = new IdentityHashMap<>();

    private record Wrapped(IEventListener[] original, IEventListener[] timed) {}

    private record Key(Object listener, String event) {}

    private EventTiming() {}

    private static final class Timed implements IEventListener {

        private final IEventListener inner;
        private final Object listener;
        private final Map<Class<?>, Key> events = new ConcurrentHashMap<>();

        private Timed(IEventListener inner, Object listener) {
            this.inner = inner;
            this.listener = listener;
        }

        @Override
        public void invoke(Event event) {
            ProfileSession session = ProfileSession.current();
            if (session == null) {
                inner.invoke(event);
                return;
            }
            Key key = events.computeIfAbsent(event.getClass(), type -> new Key(listener, eventName(type)));
            long outer = session.enter();
            long start = System.nanoTime();
            try {
                inner.invoke(event);
            } finally {
                session.record(Category.EVENTS, key, start, outer);
            }
        }

        @Override
        public String listenerName() {
            return inner.listenerName();
        }
    }

    public static String describe(Object key) {
        Object listener = key instanceof Key entry ? entry.listener : key;
        try {
            if (listener == null) {
                return null;
            }
            String name = listener.toString();
            return name.startsWith("ASM: ") ? "@SubscribeEvent: " + name.substring(5) : name;
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static String eventOf(Object key) {
        return key instanceof Key entry ? entry.event : null;
    }

    private static String eventName(Class<?> type) {
        String name = type.getName();
        return name.substring(name.lastIndexOf('.') + 1).replace('$', '.');
    }

    private static Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void lookUpFields() throws ReflectiveOperationException {
        busId = field(EventBus.class, "busID").getInt(MinecraftForge.EVENT_BUS);
        registrations = field(EventBus.class, "listeners");
        allLists = field(ListenerList.class, "allLists");
        lists = field(ListenerList.class, "lists");
        Class<?> instanceType = lists.getType().getComponentType();
        listenerCache = MethodHandles.privateLookupIn(instanceType, MethodHandles.lookup())
            .findVarHandle(instanceType, "listeners", IEventListener[].class);
    }

    @SuppressWarnings("unchecked")
    public static synchronized void install(ScanMode mode) {
        if (broken) {
            return;
        }
        try {
            active.add(mode);
            if (listenerCache == null) {
                lookUpFields();
            }
            List<ListenerList> listsSnapshot;
            synchronized (ListenerList.class) {
                listsSnapshot = List.copyOf((List<ListenerList>) allLists.get(null));
            }
            Map<IEventListener, Object> owners = new IdentityHashMap<>();
            Map<Object, List<IEventListener>> registered =
                (Map<Object, List<IEventListener>>) registrations.get(MinecraftForge.EVENT_BUS);
            registered.forEach((owner, listeners) -> {
                for (IEventListener listener : listeners.toArray(IEventListener[]::new)) {
                    if (listener != null && !(listener instanceof ASMEventHandler)) {
                        owners.put(listener, owner);
                    }
                }
            });
            for (ListenerList list : listsSnapshot) {
                Object[] instances = (Object[]) lists.get(list);
                if (busId >= instances.length) {
                    continue;
                }
                Object instance = instances[busId];
                IEventListener[] current = (IEventListener[]) listenerCache.getVolatile(instance);
                Wrapped prior = wrapped.get(instance);
                if (current == null || current.length == 0 || prior != null && current == prior.timed) {
                    continue;
                }
                IEventListener[] timed = current.clone();
                for (int i = 0; i < timed.length; i++) {
                    IEventListener listener = timed[i];
                    if (!(listener instanceof EventPriority)) {
                        timed[i] = timers.computeIfAbsent(listener,
                            inner -> new Timed(inner, owners.getOrDefault(inner, inner)));
                    }
                }
                if (listenerCache.compareAndSet(instance, current, timed)) {
                    wrapped.put(instance, new Wrapped(current, timed));
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            LagFinder.LOG.warn("LagFinder could not time Forge event listeners", e);
            active.clear();
            restore();
        }
    }

    public static synchronized void uninstall(ScanMode mode) {
        if (active.remove(mode) && active.isEmpty()) {
            restore();
        }
    }

    private static void restore() {
        for (Map.Entry<Object, Wrapped> entry : wrapped.entrySet()) {
            Wrapped cache = entry.getValue();
            listenerCache.compareAndSet(entry.getKey(), cache.timed, cache.original);
        }
        wrapped.clear();
        timers.clear();
    }
}
