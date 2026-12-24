package com.studiobing.wishes.twitch;

import com.studiobing.wishes.Wishes;

import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads one channel's chat, on a thread of its own. Twitch chat is IRC, and anyone may read it without an account:
 * the nickname "justinfan" plus a number is how Twitch's own logged-out viewers do it. Lost connections are tried
 * again, a little longer apart each time, up to a minute.
 */
final class TwitchChat {
    private static final String HOST = "irc.chat.twitch.tv";
    private static final int PORT = 6697;

    private final String channel;
    private final String nick = "justinfan" + (10000 + new java.util.Random().nextInt(89999));
    private volatile boolean open = true;
    private volatile Socket socket;
    /** Whether chat was being read, so a lost connection is told only once and a found one only once. */
    private boolean reading, told;

    TwitchChat(String channel) {
        this.channel = channel;
        Thread t = new Thread(this::run, "Wishes Twitch #" + channel);
        t.setDaemon(true);
        t.start();
    }

    void close() {
        open = false;
        try {
            Socket s = socket;
            if (s != null) s.close();
        } catch (IOException ignored) {
        }
    }

    private void run() {
        int wait = 2;
        while (open) {
            boolean asked = false;
            try (Socket s = SSLSocketFactory.getDefault().createSocket(HOST, PORT)) {
                socket = s;
                // Twitch asks every five minutes or so whether anyone's still there. Silence past six means it's gone.
                s.setSoTimeout(360_000);
                Writer out = new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8);
                BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                send(out, "CAP REQ :twitch.tv/tags twitch.tv/commands");
                send(out, "PASS SCHMOOPIIE");
                send(out, "NICK " + nick);
                send(out, "JOIN #" + channel);
                String line;
                while (open && (line = in.readLine()) != null) {
                    if (line.startsWith("PING")) send(out, "PONG" + line.substring(4));
                    else if (read(line)) {
                        asked = true;
                        break;
                    }
                    if (reading) wait = 2;
                }
            } catch (IOException e) {
                if (open) Wishes.LOG.info("Twitch chat #{}: {}", channel, e.toString());
            }
            if (!open) return;
            // Twitch moving us to another of its servers isn't news. Straight back, as if nothing happened.
            if (asked) continue;
            if (reading) Twitch.status(channel, "Twitch chat disconnected");
            else if (!told) Twitch.status(channel, "Can't reach Twitch chat");
            reading = false;
            told = true;
            try {
                Thread.sleep(wait * 1000L);
            } catch (InterruptedException e) {
                return;
            }
            wait = Math.min(60, wait * 2);
        }
    }

    private static void send(Writer out, String line) throws IOException {
        out.write(line + "\r\n");
        out.flush();
    }

    /** One line from Twitch. True if Twitch asked to connect again. */
    private boolean read(String line) {
        Map<String, String> tags = new HashMap<>();
        if (line.startsWith("@")) {
            int space = line.indexOf(' ');
            if (space < 0) return false;
            for (String tag : line.substring(1, space).split(";")) {
                int eq = tag.indexOf('=');
                if (eq > 0) tags.put(tag.substring(0, eq), unescape(tag.substring(eq + 1)));
            }
            line = line.substring(space + 1);
        }
        String from = "";
        if (line.startsWith(":")) {
            int space = line.indexOf(' ');
            if (space < 0) return false;
            from = line.substring(1, space);
            line = line.substring(space + 1);
        }
        int colon = line.indexOf(" :");
        String text = colon >= 0 ? line.substring(colon + 2) : "";
        String[] words = (colon >= 0 ? line.substring(0, colon) : line).split(" ");
        String login = from.contains("!") ? from.substring(0, from.indexOf('!')) : from;
        switch (words[0]) {
            case "JOIN" -> {
                if (login.equals(nick) && !reading) {
                    reading = true;
                    told = false;
                    Twitch.status(channel, "Twitch chat connected");
                }
            }
            case "RECONNECT" -> {
                return true;
            }
            case "PRIVMSG" -> {
                // "/me waves" arrives wrapped as an action.
                if (text.startsWith("\u0001ACTION ") && text.endsWith("\u0001")) text = text.substring(8, text.length() - 1);
                String name = tags.getOrDefault("display-name", "");
                Twitch.chat(channel, tags.getOrDefault("user-id", login), login, name.isBlank() ? login : name, tags.get("color"), text);
            }
            default -> { }
        }
        return false;
    }

    private static String unescape(String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '\\' || i + 1 >= value.length()) {
                out.append(c);
                continue;
            }
            char n = value.charAt(++i);
            out.append(switch (n) {
                case 's' -> ' ';
                case ':' -> ';';
                case 'r' -> '\r';
                case 'n' -> '\n';
                default -> n;
            });
        }
        return out.toString();
    }
}
