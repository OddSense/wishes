package com.studiobing.wishes;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;

/** A big file fetched once into the game folder. After that nothing in this mod ever goes online. */
public final class Fetch {
    private final String url, name, sha256;
    private final long size;
    private volatile int percent = -1;

    public Fetch(String url, String sha256, long size) {
        this.url = url;
        this.name = url.substring(url.lastIndexOf('/') + 1);
        this.sha256 = sha256;
        this.size = size;
    }

    /** How far along, or -1 when nothing is being downloaded. */
    public int percent() {
        return percent;
    }

    public Path get() throws Exception {
        Path dir = FabricLoader.getInstance().getGameDir().resolve("wishes");
        Path file = dir.resolve(name);
        if (Files.exists(file) && Files.size(file) == size) return file;
        Files.createDirectories(dir);
        if (moved(file)) return file;
        try {
            download(dir.resolve(name + ".part"), file);
        } finally {
            percent = -1;
        }
        return file;
    }

    /** The very same file in another folder of the game, from when that folder still had another name. Nobody should download a gigabyte twice. */
    private boolean moved(Path file) {
        try (var folders = Files.newDirectoryStream(FabricLoader.getInstance().getGameDir(), Files::isDirectory)) {
            for (Path folder : folders) {
                Path old = folder.resolve(name);
                if (!Files.isRegularFile(old) || Files.size(old) != size) continue;
                Files.move(old, file);
                try (var left = Files.list(folder)) {
                    if (left.findAny().isEmpty()) Files.delete(folder);
                }
                return true;
            }
        } catch (IOException e) {
            Wishes.LOG.warn("Couldn't look for {}", name, e);
        }
        return Files.exists(file);
    }

    /** Picks up where a stopped download left off, and only accepts the exact file this mod was tested with. */
    private void download(Path part, Path file) throws Exception {
        long have = Files.exists(part) ? Files.size(part) : 0;
        if (have > size) {
            Files.delete(part);
            have = 0;
        }
        percent = (int) (have * 100 / size);
        if (have < size) {
            HttpClient web = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();
            HttpRequest.Builder ask = HttpRequest.newBuilder(URI.create(url));
            if (have > 0) ask.header("Range", "bytes=" + have + "-");
            HttpResponse<InputStream> got = web.send(ask.build(), HttpResponse.BodyHandlers.ofInputStream());
            if (got.statusCode() != 200 && got.statusCode() != 206) throw new IOException("Download refused: " + got.statusCode());
            boolean more = got.statusCode() == 206;
            if (!more) have = 0;
            try (InputStream in = got.body(); OutputStream out = Files.newOutputStream(part, StandardOpenOption.CREATE,
                    more ? StandardOpenOption.APPEND : StandardOpenOption.TRUNCATE_EXISTING)) {
                byte[] buffer = new byte[1 << 16];
                for (int n; (n = in.read(buffer)) > 0; ) {
                    out.write(buffer, 0, n);
                    have += n;
                    percent = (int) (have * 100 / size);
                }
            }
        }
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(part)) {
            byte[] buffer = new byte[1 << 16];
            for (int n; (n = in.read(buffer)) > 0; ) sha.update(buffer, 0, n);
        }
        if (!HexFormat.of().formatHex(sha.digest()).equals(sha256)) {
            Files.delete(part);
            throw new IOException("The downloaded file was damaged");
        }
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
