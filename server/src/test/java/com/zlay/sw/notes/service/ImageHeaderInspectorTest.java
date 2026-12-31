package com.zlay.sw.notes.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** 图片魔数校验单元测试：不依赖 Spring 与数据库，可随时运行。 */
class ImageHeaderInspectorTest {

    @Test
    void detectsPngAndReadsSize() {
        byte[] head = new byte[24];
        head[0] = (byte) 0x89;
        head[1] = 'P';
        head[2] = 'N';
        head[3] = 'G';
        head[4] = 0x0D;
        head[5] = 0x0A;
        head[6] = 0x1A;
        head[7] = 0x0A;
        System.arraycopy("IHDR".getBytes(StandardCharsets.US_ASCII), 0, head, 12, 4);
        head[19] = 100; // width = 100
        head[23] = 50;  // height = 50

        ImageHeaderInspector.Inspection result = ImageHeaderInspector.inspect(head);
        assertNotNull(result);
        assertEquals("png", result.ext());
        assertEquals("image/png", result.mime());
        assertEquals(100, result.width());
        assertEquals(50, result.height());
    }

    @Test
    void detectsGifWebpAndJpeg() {
        byte[] gif = new byte[12];
        System.arraycopy("GIF89a".getBytes(StandardCharsets.US_ASCII), 0, gif, 0, 6);
        gif[6] = 12;
        gif[8] = 8;
        ImageHeaderInspector.Inspection g = ImageHeaderInspector.inspect(gif);
        assertNotNull(g);
        assertEquals("gif", g.ext());
        assertEquals(12, g.width());
        assertEquals(8, g.height());

        byte[] webp = new byte[12];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, webp, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, webp, 8, 4);
        ImageHeaderInspector.Inspection w = ImageHeaderInspector.inspect(webp);
        assertNotNull(w);
        assertEquals("webp", w.ext());

        byte[] jpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00};
        ImageHeaderInspector.Inspection j = ImageHeaderInspector.inspect(jpeg);
        assertNotNull(j);
        assertEquals("jpg", j.ext());
        assertEquals("image/jpeg", j.mime());
    }

    @Test
    void rejectsNonImageBytes() {
        assertNull(ImageHeaderInspector.inspect("<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)));
        assertNull(ImageHeaderInspector.inspect(new byte[]{1, 2, 3}));
        assertNull(ImageHeaderInspector.inspect(null));
    }
}
