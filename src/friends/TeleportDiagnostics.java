package friends;

import dev.papertrail.*;
import dev.papertrail.paper.*;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Spider;

/** Owns diagnostic resources only. Gameplay remains independent of output settings. */
final class TeleportDiagnostics implements AutoCloseable {
    private final Friends plugin;
    final Diagnostics log;
    private final PaperObserver observer;
    private JsonLines file;
    private boolean warned;

    TeleportDiagnostics(Friends plugin) {
        this.plugin = plugin;
        log = new Diagnostics(plugin.getName(), plugin.getPluginMeta().getVersion(),
                Bukkit::getCurrentTick, System::nanoTime, () -> console() || json(), 4096,
                this::write, error -> warn(error.toString()));
        observer = new PaperObserver(plugin, log, "teleport",
                e -> e instanceof Spider s && plugin.pets.owner(s) != null,
                (e, fields) -> plugin.ai.context((Spider)e, null, fields));
    }

    private boolean console() { return plugin.getConfig().getBoolean("teleport-debug"); }
    private boolean json() { return plugin.getConfig().getBoolean("teleport-jsonl"); }

    private void warn(String message) {
        if (!warned) plugin.getLogger().warning("Teleport diagnostics: " + message);
        warned = true;
    }

    static void search(Map<String,Object> fields, Operation operation, List<Companions.Attempt> attempts,
                       boolean fallback, int previous) {
        var rows = new ArrayList<Map<String,Object>>();
        for (var a : attempts) {
            String reason = a.reason();
            operation.candidate(reason == null ? null : reason.split("[:@]", 2)[0]);
            rows.add(Map.of("dx", a.offset().x(), "dy", a.dy(), "dz", a.offset().z(),
                    "result", reason == null ? "valid" : reason));
        }
        fields.put("searchDurationMicros", operation.micros());
        fields.put("fallback", fallback);
        fields.put("candidates", operation.evaluated());
        fields.put("previousFailures", previous);
        fields.put("rejections", operation.rejections());
        fields.put("attempts", rows);
    }

    private void write(DiagnosticEvent event) {
        if (console()) {
            try { plugin.getLogger().info(render(event)); }
            catch (RuntimeException ex) { log.report(ex); }
        }
        if (!json()) return;
        if (file == null)
            file = new JsonLines(plugin.getDataFolder().toPath().resolve("teleports.jsonl"), 512);
        file.accept(event);
        if (file.failure() != null) warn(file.failure().toString());
        else if (file.dropped() > 0) warn("JSONL queue full, events dropped");
    }

    private static String position(Object value) {
        var p = (Map<?,?>) value;
        return String.format(Locale.ROOT, "%s(%.2f,%.2f,%.2f)", p.get("world"), p.get("x"), p.get("y"), p.get("z"));
    }

    // Keep the existing text log usable alongside the structured sink.
    private static String render(DiagnosticEvent event) {
        var fields = event.fields();
        var spider = (Map<?,?>) fields.get("entity");
        var line = new StringBuilder("[teleport] tick=").append(event.tick())
                .append(" spider=").append(event.subject().id()).append(" owner=").append(fields.get("owner"))
                .append(" spiderWidth=").append(spider.get("width"))
                .append(" pathfindingActive=").append(spider.get("pathfindingActive"))
                .append(" consecutiveFailures=").append(fields.get("consecutiveFailures"))
                .append(" state=").append(event.state()).append(" spiderAt=").append(position(spider.get("position")));
        if (fields.get("player") instanceof Map<?,?> player) {
            var v = (List<?>) player.get("velocity");
            line.append(" ownerGrounded=").append(player.get("grounded"))
                    .append(" ownerFlying=").append(player.get("flying"))
                    .append(" ownerGameMode=").append(player.get("gameMode"))
                    .append(String.format(Locale.ROOT," ownerVelocity=(%.3f,%.3f,%.3f)",v.get(0),v.get(1),v.get(2)));
        }
        if (fields.containsKey("ticksSinceTeleport"))
            for (String key : List.of("grounded","fallDistance","verticalVelocity"))
                line.append(' ').append(key).append('=').append(spider.get(key));
        fields.forEach((key, value) -> {
            switch (key) {
                case "entity", "owner", "player", "consecutiveFailures" -> {}
                case "start", "goal", "lastTeleportDestination" -> line.append(' ').append(key).append('=').append(position(value));
                case "attempts" -> {
                    var attempts = new StringJoiner(" ", " attempts=", "");
                    for (Object candidate : (List<?>) value) {
                        var a = (Map<?,?>) candidate;
                        attempts.add(a.get("dx") + "," + a.get("dy") + "," + a.get("dz") + "=" + a.get("result"));
                    }
                    line.append(attempts);
                }
                case "ticksSinceTeleport" -> line.append(" ticksSinceTeleport=").append(value == null ? "none" : value);
                default -> line.append(' ').append(key).append('=').append(value);
            }
        });
        return line.toString();
    }

    void reload() {
        log.clear();
        if (file != null) {
            file.close();
            if (file.failure() != null) warn(file.failure().toString());
            if (file.dropped() > 0) plugin.getLogger().warning("Dropped teleport events: " + file.dropped());
            file = null;
        }
        warned = false;
    }

    @Override public void close() {
        observer.close();
        reload();
    }
}
