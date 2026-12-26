package cc.tonyhook.davidia.core.branding;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;

public final class Artwork {
    private static final int MASTER_SIZE = 1024;

    public enum Kind {
        LOGIN(MediaType.IMAGE_JPEG),
        FAVICON(new MediaType("image", "x-icon")),
        PNG(MediaType.IMAGE_PNG),
        APPLE(MediaType.IMAGE_PNG),
        SMALL(MediaType.IMAGE_PNG),
        LARGE(MediaType.IMAGE_PNG),
        MASTER(MediaType.IMAGE_PNG);

        final MediaType mediaType;

        Kind(MediaType mediaType) {
            this.mediaType = mediaType;
        }
    }

    public record Asset(byte[] bytes, String digest) {
        Asset(byte[] bytes) {
            this(bytes, hash(bytes));
        }

        private static String hash(byte[] bytes) {
            try {
                return HexFormat.of()
                        .formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            } catch (NoSuchAlgorithmException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    private record DecodedImage(byte[] bytes, String format, BufferedImage image) {
        void requireMaster(String expectedFormat) throws IOException {
            if (!expectedFormat.equalsIgnoreCase(format)) {
                throw new IOException("Expected " + expectedFormat + " master, got " + format);
            }
            if (image.getWidth() != MASTER_SIZE || image.getHeight() != MASTER_SIZE) {
                throw new IOException("Invalid " + expectedFormat + " master dimensions");
            }
        }
    }

    // Bundled masters are already encoded. Validate them without recompressing the JPEG.
    public static Map<Kind, Asset> bundled(String directory) throws IOException {
        var illustration = decode(directory + "/illustration.jpg");
        var icon = decode(directory + "/icon.png");

        illustration.requireMaster("JPEG");
        icon.requireMaster("PNG");

        return variants(illustration, icon);
    }

    public static Map<Kind, Asset> prepare(byte[] illustrationBytes, byte[] iconBytes)
            throws IOException {
        var illustration = decode(illustrationBytes).image();
        var icon = decode(iconBytes).image();
        if (icon.getWidth() != icon.getHeight()) {
            throw new IOException("Expected square icon");
        }

        int side = Math.min(illustration.getWidth(), illustration.getHeight());
        var crop = illustration.getSubimage((illustration.getWidth() - side) / 2,
                (illustration.getHeight() - side) / 2,
                side,
                side);

        return variants(encode(crop, MASTER_SIZE, "JPEG"), encode(icon, MASTER_SIZE, "PNG"));
    }

    private static Map<Kind, Asset> variants(DecodedImage illustration, DecodedImage icon)
            throws IOException {
        var result = new EnumMap<Kind, Asset>(Kind.class);
        result.put(Kind.LOGIN, new Asset(illustration.bytes()));
        result.put(Kind.MASTER, new Asset(icon.bytes()));

        result.put(Kind.PNG, new Asset(png(icon.image(), 32)));
        result.put(Kind.APPLE, new Asset(png(icon.image(), 180)));
        result.put(Kind.SMALL, new Asset(png(icon.image(), 192)));
        result.put(Kind.LARGE, new Asset(png(icon.image(), 512)));
        result.put(Kind.FAVICON, new Asset(ico(icon.image())));

        return result;
    }

    // ICO contains a six-byte header and one 16-byte directory entry per embedded PNG.
    private static byte[] ico(BufferedImage icon) throws IOException {
        int[] sizes = {16, 32, 48};
        var directory = ByteBuffer.allocate(6 + 16 * sizes.length)
                .order(ByteOrder.LITTLE_ENDIAN);
        directory.putShort((short) 0).putShort((short) 1).putShort((short) sizes.length);

        var pixels = new ByteArrayOutputStream();
        for (int size : sizes) {
            byte[] data = png(icon, size);
            directory.put((byte) size)
                    .put((byte) size)
                    .putShort((short) 0)
                    .putShort((short) 1)
                    .putShort((short) 32)
                    .putInt(data.length)
                    .putInt(directory.capacity() + pixels.size());
            pixels.write(data);
        }

        var result = new ByteArrayOutputStream();
        result.write(directory.array());
        pixels.writeTo(result);
        return result.toByteArray();
    }

    private static byte[] png(BufferedImage source, int size) throws IOException {
        return encode(source, size, "PNG").bytes();
    }

    private static DecodedImage decode(String resource) throws IOException {
        return decode(new ClassPathResource(resource).getContentAsByteArray());
    }

    private static DecodedImage decode(byte[] data) throws IOException {
        if (data.length > 12 * 1024 * 1024) {
            throw new IOException("Image too large");
        }

        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("Invalid image");
            }

            var reader = readers.next();
            try {
                reader.setInput(input);
                String format = reader.getFormatName();
                if (!"png".equalsIgnoreCase(format) && !"jpeg".equalsIgnoreCase(format)) {
                    throw new IOException("Expected PNG or JPEG");
                }

                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w < 256 || h < 256 || w > 2048 || h > 2048) {
                    throw new IOException("Invalid dimensions");
                }

                return new DecodedImage(data, format, reader.read(0));
            } finally {
                reader.dispose();
            }
        }
    }

    private static DecodedImage encode(BufferedImage source, int size, String format)
            throws IOException {
        var target = new BufferedImage(
                size,
                size,
                format.equals("JPEG")
                        ? BufferedImage.TYPE_INT_RGB
                        : BufferedImage.TYPE_INT_ARGB);

        var graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(source, 0, 0, size, size, null);
        } finally {
            graphics.dispose();
        }

        var bytes = new ByteArrayOutputStream();
        if (!ImageIO.write(target, format, bytes)) {
            throw new IOException("Missing image encoder");
        }

        return new DecodedImage(bytes.toByteArray(), format, target);
    }
}
