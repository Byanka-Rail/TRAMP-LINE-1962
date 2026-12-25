package com.byankarail.asdic;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 게임 파일(index.html)의 보관과 갱신. 화면과 무관한 부분만 둔다.
 *   index.html      지금 쓰는 판
 *   index.next.html 다 받아 확인까지 끝난 새 판. 앱을 켤 때나 "지금 적용"에서 index.html 이 된다.
 *   index.part.html 받는 중인 파일
 * 판 번호는 게임 파일 맨 위 "BUILD: ASDIC HUNTER v31.48" 주석에서 읽는다.
 */
final class GameContent {
    interface Source { InputStream open() throws IOException; }

    private static final Pattern BUILD = Pattern.compile("BUILD:\\s*ASDIC HUNTER v(\\d{1,6}(?:\\.\\d{1,6})*)");
    private static final int HEAD_BYTES = 64 * 1024;
    private static final long MIN_BYTES = 500L * 1024L;
    private static final long MAX_BYTES = 20L * 1024L * 1024L;

    private final Source bundled;
    private final String url;
    private final File active, next, part;

    GameContent(File dir, Source bundled, String url) {
        dir.mkdirs();
        this.bundled = bundled;
        this.url = url;
        active = new File(dir, "index.html");
        next = new File(dir, "index.next.html");
        part = new File(dir, "index.part.html");
    }

    /** 받아 둔 새 판이 있으면 바꾸고, APK 에 든 판이 더 새것이면 그것을 쓴다. 띄울 파일을 돌려준다. */
    synchronized File prepare() throws IOException {
        if (next.exists()) {
            if (compare(version(next), version(active)) > 0) move(next, active);
            else next.delete();
        }
        String inApk;
        try (InputStream in = bundled.open()) { inApk = versionIn(in); }
        if (!active.exists() || compare(inApk, version(active)) > 0) {
            try (InputStream in = bundled.open()) { copy(in, part); }
            move(part, active);
        }
        return active;
    }

    String current() { return version(active); }

    /** 새 판이 있으면 받아서 확인하고 그 번호를, 이미 최신이면 null 을 돌려준다. 실패하면 예외. */
    synchronized String fetch() throws IOException {
        String latest;
        HttpURLConnection c = open(true);
        try (InputStream in = c.getInputStream()) { latest = versionIn(in); }
        finally { c.disconnect(); }
        if (latest == null) throw new IOException("no version");
        if (compare(latest, version(active)) <= 0) return null;
        if (latest.equals(version(next))) return latest;

        try {
            c = open(false);
            try (InputStream in = c.getInputStream()) { copy(in, part); }
            finally { c.disconnect(); }
            // 받다 끊긴 파일이나 엉뚱한 응답은 쓰지 않는다
            String got = version(part);
            if (compare(got, latest) < 0 || part.length() < MIN_BYTES || !complete(part))
                throw new IOException("bad file");
            move(part, next);
            return got;
        } finally {
            part.delete();
        }
    }

    private HttpURLConnection open(boolean headOnly) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        c.setUseCaches(false);
        c.setRequestProperty("User-Agent", "ASDIC-HUNTER-Android");
        if (headOnly) c.setRequestProperty("Range", "bytes=0-" + (HEAD_BYTES - 1));
        int code = c.getResponseCode();
        if (code != 200 && !(headOnly && code == 206)) {
            c.disconnect();
            throw new IOException("HTTP " + code);
        }
        return c;
    }

    private static void copy(InputStream in, File to) throws IOException {
        try (FileOutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[16384];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_BYTES) throw new IOException("too large");
                out.write(buf, 0, n);
            }
            out.getFD().sync();
        }
    }

    /** 같은 폴더 안의 이름 바꾸기라 덮어쓰기까지 한 번에 끝난다. */
    private static void move(File from, File to) throws IOException {
        if (!from.renameTo(to)) throw new IOException("rename failed");
    }

    private static boolean complete(File f) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] tail = new byte[(int) Math.min(256, r.length())];
            r.seek(r.length() - tail.length);
            r.readFully(tail);
            return new String(tail, StandardCharsets.UTF_8).trim().endsWith("</html>");
        }
    }

    private static String version(File f) {
        if (!f.exists()) return null;
        try (InputStream in = new FileInputStream(f)) { return versionIn(in); }
        catch (IOException e) { return null; }
    }

    private static String versionIn(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while (out.size() < HEAD_BYTES && (n = in.read(buf)) > 0) out.write(buf, 0, n);
        Matcher m = BUILD.matcher(out.toString("UTF-8"));
        return m.find() ? m.group(1) : null;
    }

    /** null(번호를 모름)은 가장 낮은 판으로 친다. */
    static int compare(String a, String b) {
        String[] x = (a == null ? "0" : a).split("\\."), y = (b == null ? "0" : b).split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int d = Integer.compare(i < x.length ? Integer.parseInt(x[i]) : 0, i < y.length ? Integer.parseInt(y[i]) : 0);
            if (d != 0) return d;
        }
        return 0;
    }
}
