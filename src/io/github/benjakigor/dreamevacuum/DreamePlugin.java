// SPDX-License-Identifier: Apache-2.0
package io.github.benjakigor.dreamevacuum;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Keeps the rooms picked on the Dreame Vacuum card, so the card needs no Home Assistant helper.
 *
 * <p>The card runs the commands below through {@code ks://plugin/dreame-vacuum/...} links. The picked rooms are
 * published as card data {@code dreame.sel}, a list of {@code entity|map|roomId} tokens that the card template reads.
 * The only Home Assistant call the plugin ever makes is {@code dreame_vacuum.vacuum_clean_segment} on the vacuum it
 * was given, and only after the arguments pass the checks below.
 */
public final class DreamePlugin implements KioskPlugin {
    private static final Pattern ENTITY = Pattern.compile("vacuum\\.[a-z0-9_]{1,60}");
    private static final Pattern ROOM = Pattern.compile("[0-9]{1,3}");
    private static final int MAX_TOKENS = 200;

    private PluginHost host;
    private final Set<String> selected = new LinkedHashSet<>();

    @Override public void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        publish();
    }

    @Override public void configure(Map<String, Object> settings) {}
    @Override public void onEvent(String event, Map<String, Object> payload) {}
    @Override public void stop() {}

    @Override public void execute(String command, Map<String, Object> arguments) {
        try {
            List<String> args = args(arguments);
            if (args.size() < 2) return;
            String entity = args.get(0);
            String map = args.get(1);
            if (!ENTITY.matcher(entity).matches() || map.isEmpty() || map.length() > 64 || map.indexOf('|') >= 0) {
                host.status("Ignored a command with an invalid vacuum or map", true);
                return;
            }
            String prefix = entity + "|" + map + "|";
            switch (command) {
                case "toggle":
                    if (args.size() >= 3 && ROOM.matcher(args.get(2)).matches()) toggle(prefix + args.get(2));
                    break;
                case "clear":
                    clear(prefix);
                    break;
                case "all":
                    selectAll(entity, map, prefix);
                    break;
                case "clean":
                    int repeats = args.size() >= 3 && args.get(2).matches("[1-3]") ? Integer.parseInt(args.get(2)) : 1;
                    clean(entity, prefix, repeats);
                    break;
                default:
                    break;
            }
        } catch (Throwable error) {
            host.status(String.valueOf(error.getMessage()), true);
        }
    }

    private static List<String> args(Map<String, Object> arguments) {
        List<String> out = new ArrayList<>();
        Object value = arguments == null ? null : arguments.get("args");
        if (value instanceof List) for (Object part : (List<?>) value) out.add(String.valueOf(part));
        return out;
    }

    private synchronized void toggle(String token) {
        if (!selected.remove(token) && selected.size() < MAX_TOKENS) selected.add(token);
        publish();
    }

    private synchronized void clear(String prefix) {
        removeWithPrefix(prefix);
        publish();
    }

    private void removeWithPrefix(String prefix) {
        List<String> drop = new ArrayList<>();
        for (String token : selected) if (token.startsWith(prefix)) drop.add(token);
        selected.removeAll(drop);
    }

    private synchronized List<Integer> picked(String prefix) {
        List<Integer> ids = new ArrayList<>();
        for (String token : selected) if (token.startsWith(prefix)) ids.add(Integer.parseInt(token.substring(prefix.length())));
        Collections.sort(ids);
        return ids;
    }

    /** Reads the vacuum's rooms for the current map and selects every one of them. */
    private void selectAll(String entity, String map, String prefix) {
        host.executeCommand("getHaEntityState", Collections.singletonMap("entityId", entity), (ok, data, error) -> {
            if (!ok || !(data instanceof Map)) {
                host.status("Could not read " + entity + ": " + error, true);
                return;
            }
            Object attributes = ((Map<?, ?>) data).get("attributes");
            Object rooms = attributes instanceof Map ? ((Map<?, ?>) attributes).get("rooms") : null;
            Object floor = rooms instanceof Map ? ((Map<?, ?>) rooms).get(map) : null;
            Iterable<?> entries = floor instanceof List ? (List<?>) floor
                    : floor instanceof Map ? ((Map<?, ?>) floor).values() : Collections.emptyList();
            synchronized (DreamePlugin.this) {
                for (Object entry : entries) {
                    Object id = entry instanceof Map ? ((Map<?, ?>) entry).get("id") : null;
                    if (id instanceof Number && selected.size() < MAX_TOKENS) selected.add(prefix + ((Number) id).intValue());
                }
                publish();
            }
        });
    }

    private void clean(String entity, String prefix, int repeats) {
        List<Integer> ids = picked(prefix);
        if (ids.isEmpty()) {
            host.status("No rooms selected", false);
            return;
        }
        Map<String, Object> data = new HashMap<>();
        data.put("segments", new ArrayList<Object>(ids));
        data.put("repeats", repeats);
        Map<String, Object> message = new HashMap<>();
        message.put("type", "call_service");
        message.put("domain", "dreame_vacuum");
        message.put("service", "vacuum_clean_segment");
        message.put("service_data", data);
        message.put("target", Collections.singletonMap("entity_id", entity));
        host.haCall(message, (ok, result, error) -> {
            if (!ok) {
                host.status("Cleaning failed: " + error, true);
                return;
            }
            host.status("Cleaning " + ids.size() + " room(s)", false);
            synchronized (DreamePlugin.this) {
                removeWithPrefix(prefix);
                publish();
            }
        });
    }

    private void publish() {
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("sel", new ArrayList<Object>(selected));
            host.publishCardData("dreame", data);
        } catch (Throwable error) {
            host.status(String.valueOf(error.getMessage()), true);
        }
    }
}
