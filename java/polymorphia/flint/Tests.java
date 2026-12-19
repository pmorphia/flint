package polymorphia.flint;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Comparator;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.server.MinecraftServer;

/** `flint test`: runs a mod's test_ functions in a started server, then stops it. */
final class Tests {
    private Tests() {}

    static Player player(String name) {
        var level = Flint.server.overworld();
        var player = FakePlayer.get(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
        player.getInventory().clearContent();
        var spawn = level.getRespawnData().pos();
        player.snapTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
        return Player.of(player);
    }

    static void run(MinecraftServer server, String className) {
        try {
            var tests = Arrays.stream(Class.forName(className).getDeclaredMethods())
                    .filter(m -> Modifier.isPublic(m.getModifiers()))
                    .filter(m -> !m.getName().startsWith("flint$")) // the library's own functions
                    .filter(m -> m.getName().substring(m.getName().lastIndexOf('$') + 1).startsWith("test_"))
                    .sorted(Comparator.comparing(Method::getName))
                    .toList();
            for (var test : tests)
                System.out.println("[flint test] " + test.getName() + ": " + result(test));
            System.out.println("[flint test] done");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        } finally {
            if (server.isDedicatedServer())
                server.halt(false);
            else
                Client.stop();
        }
    }

    private static String result(Method test) {
        var types = test.getParameterTypes();
        try {
            if (types.length == 0)
                test.invoke(null);
            else if (types.length == 1 && types[0] == Player.class)
                test.invoke(null, player("Tester"));
            else
                return "failed: a test takes nothing, or one flint.Player";
            return "ok";
        } catch (InvocationTargetException e) {
            var cause = e.getCause();
            int line = 0;
            for (var frame : cause.getStackTrace())
                if (frame.getMethodName().equals(test.getName()))
                    line = frame.getLineNumber();
            var message = cause.getMessage() == null ? cause.toString() : cause.getMessage();
            return "failed" + (line > 0 ? " on line " + line : "") + ": " + message.replace('\n', ' ');
        } catch (IllegalAccessException e) {
            return "failed: " + e;
        }
    }
}
