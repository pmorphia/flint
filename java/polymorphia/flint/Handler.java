package polymorphia.flint;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

/**
 * A function of a mod, found by its name. Names are checked when they are given, so a typing
 * mistake stops the mod at startup with a message rather than failing when the event happens.
 */
final class Handler {
    private static final StackWalker walker = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private static final Map<Class<?>, String> mods = new ConcurrentHashMap<>();
    final String mod;
    private final Method method;

    private Handler(Method method, String mod) {
        this.method = method;
        this.mod = mod;
    }

    /** The mod's class: the nearest caller outside this package. */
    static Class<?> caller() {
        var here = Handler.class.getPackageName();
        return walker.walk(frames -> frames.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(c -> !c.getPackageName().equals(here))
                .findFirst()
                .orElseThrow());
    }

    /** The id of the mod that is calling. */
    static String callerMod() {
        return mods.computeIfAbsent(caller(), c -> {
            var file = c.getName().replace('.', '/') + ".class";
            return FabricLoader.getInstance().getAllMods().stream()
                    .filter(m -> m.findPath(file).isPresent())
                    .map(m -> m.getMetadata().getId())
                    .findFirst()
                    .orElse("flint");
        });
    }

    /** A function whose parameters are the first ones of `offered`, in order. */
    static Handler find(String name, Class<?>... offered) {
        var type = caller();
        List<Method> found = new ArrayList<>();
        for (var m : type.getDeclaredMethods())
            if (Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers())
                    && !Arrays.equals(m.getParameterTypes(), new Class<?>[] {String[].class}) // the class's own main and start
                    && (m.getName().equals(name) || m.getName().endsWith("$" + name) && !m.getName().startsWith("flint$")))
                found.add(m);
        // The main file's function wins over ones of the same name in other modules.
        if (found.size() > 1)
            found.removeIf(m -> !m.getName().equals(name) && found.stream().anyMatch(o -> o.getName().equals(name)));
        if (found.isEmpty())
            throw new IllegalArgumentException("there is no function named '" + name + "'");
        if (found.size() > 1)
            throw new IllegalArgumentException("more than one module has a function named '" + name + "'");
        var method = found.get(0);
        var wanted = method.getParameterTypes();
        boolean fits = wanted.length <= offered.length;
        for (int i = 0; fits && i < wanted.length; i++)
            fits = wanted[i].isAssignableFrom(offered[i]);
        if (!fits)
            throw new IllegalArgumentException("function " + name + "(" + types(wanted)
                    + ") does not fit: it may take (" + types(offered) + "), or only the first of these");
        return new Handler(method, callerMod());
    }

    private static String types(Class<?>[] types) {
        var out = new StringBuilder();
        for (var t : types)
            out.append(out.isEmpty() ? "" : ", ").append(
                    t == long.class ? "int" : t == boolean.class ? "bool" : t == String.class ? "string"
                    : t.getPackageName().equals("polymorphia.flint") ? "flint." + t.getSimpleName() : t.getSimpleName());
        return out.toString();
    }

    Class<?>[] parameters() {
        return method.getParameterTypes();
    }

    /** Calls the function. An error in it is logged with its place and does not stop the game. */
    Object call(Object... arguments) {
        var given = new Object[method.getParameterCount()];
        System.arraycopy(arguments, 0, given, 0, given.length);
        try {
            return method.invoke(null, given);
        } catch (InvocationTargetException e) {
            var cause = e.getCause();
            var where = "";
            for (var frame : cause.getStackTrace())
                if (frame.getClassName().equals("flywheel") && frame.getLineNumber() > 0) {
                    where = " at " + frame.getFileName() + ":" + frame.getLineNumber();
                    break;
                }
            LoggerFactory.getLogger(mod).error("error in {}{}: {}", method.getName(), where, cause.toString(), cause);
            return null;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Whether the function let something happen: anything but `return false`. */
    boolean allows(Object... arguments) {
        return !Boolean.FALSE.equals(call(arguments));
    }
}
