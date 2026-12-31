package com.zlay.sw.notes.service;

import java.util.HashMap;
import java.util.Map;

/**
 * 按文件头魔数校验图片真实格式，并尽量读取宽高。
 * 安全约束：不能只信客户端 Content-Type 或文件名，魔数与扩展名必须一致。
 */
public final class ImageHeaderInspector {

    /** 允许的图片格式与扩展名、MIME 映射。 */
    private static final Map<String, String> MIME_BY_EXT = new HashMap<>();

    static {
        MIME_BY_EXT.put("jpg", "image/jpeg");
        MIME_BY_EXT.put("jpeg", "image/jpeg");
        MIME_BY_EXT.put("png", "image/png");
        MIME_BY_EXT.put("gif", "image/gif");
        MIME_BY_EXT.put("webp", "image/webp");
    }

    private ImageHeaderInspector() {
    }

    /** 检测结果：格式扩展名、MIME、可选宽高。 */
    public record Inspection(String ext, String mime, Integer width, Integer height) {
    }

    /**
     * 读取文件头并返回真实图片格式；不是允许的格式时返回 null。
     *
     * @param bytes 上传文件的字节
     * @return 检测信息，或 null
     */
    public static Inspection inspect(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return null;
        }
        if (isJpeg(bytes)) {
            int[] size = readJpegSize(bytes);
            return new Inspection("jpg", "image/jpeg", size == null ? null : size[0], size == null ? null : size[1]);
        }
        if (isPng(bytes)) {
            return new Inspection("png", "image/png", readInt(bytes, 16), readInt(bytes, 20));
        }
        if (isGif(bytes)) {
            return new Inspection("gif", "image/gif", readShort(bytes, 6), readShort(bytes, 8));
        }
        if (isWebp(bytes)) {
            return new Inspection("webp", "image/webp", null, null);
        }
        return null;
    }

    /** 取得扩展名对应的 MIME；不认识的扩展名返回 null。 */
    public static String mimeOfExtension(String ext) {
        return MIME_BY_EXT.get(ext == null ? "" : ext.toLowerCase());
    }

    private static boolean isJpeg(byte[] b) {
        return (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        return (b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
            && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A;
    }

    private static boolean isGif(byte[] b) {
        return b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8'
            && (b[4] == '7' || b[4] == '9') && b[5] == 'a';
    }

    private static boolean isWebp(byte[] b) {
        return b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
            && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private static int readInt(byte[] b, int offset) {
        if (offset + 4 > b.length) {
            return 0;
        }
        return ((b[offset] & 0xFF) << 24) | ((b[offset + 1] & 0xFF) << 16)
            | ((b[offset + 2] & 0xFF) << 8) | (b[offset + 3] & 0xFF);
    }

    private static int readShort(byte[] b, int offset) {
        if (offset + 2 > b.length) {
            return 0;
        }
        return (b[offset] & 0xFF) | ((b[offset + 1] & 0xFF) << 8);
    }

    /** 扫描 JPEG 的 SOF 段读取宽高；解析不出时返回 null，不阻塞上传。 */
    private static int[] readJpegSize(byte[] b) {
        int i = 2;
        while (i + 9 < b.length) {
            if ((b[i] & 0xFF) != 0xFF) {
                i++;
                continue;
            }
            int marker = b[i + 1] & 0xFF;
            if (marker == 0xC0 || marker == 0xC1 || marker == 0xC2) {
                int height = ((b[i + 5] & 0xFF) << 8) | (b[i + 6] & 0xFF);
                int width = ((b[i + 7] & 0xFF) << 8) | (b[i + 8] & 0xFF);
                return new int[]{width, height};
            }
            if (marker == 0xD9 || marker == 0xDA) {
                return null;
            }
            int segmentLength = ((b[i + 2] & 0xFF) << 8) | (b[i + 3] & 0xFF);
            if (segmentLength < 2) {
                return null;
            }
            i += 2 + segmentLength;
        }
        return null;
    }
}
