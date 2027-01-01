package run.halo.skillshowcase.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ServerWebInputException;

/**
 * 解压必须流式限额：声明大小不可信（未声明时为 -1），条目数在写盘前判断，
 * 超限中止后不能留下半成品文件。
 */
class ZipExtractorServiceTest {

    @TempDir
    Path tempDir;

    private final ZipExtractorService extractor = new ZipExtractorService();

    @Test
    void normalZipExtracts() throws Exception {
        Path zip = tempDir.resolve("normal.zip");
        try (var zos = new ZipOutputStream(Files.newOutputStream(zip))) {
            zos.putNextEntry(new ZipEntry("index.html"));
            zos.write("<html></html>".getBytes());
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("data.json"));
            zos.write("{}".getBytes());
            zos.closeEntry();
        }

        ZipExtractorService.Result result = extractor.extract(
            new ByteArrayInputStream(Files.readAllBytes(zip)), tempDir.resolve("out"));

        assertThat(result.fileCount()).isEqualTo(2);
        assertThat(result.extractedSize()).isEqualTo("<html></html>".length() + "{}".length());
        assertThat(Files.readString(tempDir.resolve("out/index.html"))).isEqualTo("<html></html>");
    }

    @Test
    void undeclaredSizeStreamingOverLimitThrowsAndLeavesNoPartialFile() throws Exception {
        // DEFLATED 条目的本地头不带大小（getSize() == -1），只能靠流式写入检查拦住
        Path zip = tempDir.resolve("bomb.zip");
        byte[] block = new byte[64 * 1024];
        try (var zos = new ZipOutputStream(Files.newOutputStream(zip))) {
            zos.putNextEntry(new ZipEntry("big.bin"));
            long remaining = ZipExtractorService.MAX_ENTRY_SIZE + 1024 * 1024;
            while (remaining > 0) {
                zos.write(block, 0, (int) Math.min(block.length, remaining));
                remaining -= block.length;
            }
            zos.closeEntry();
        }

        Path out = tempDir.resolve("out2");
        assertThrows(ServerWebInputException.class,
            () -> extractor.extract(new ByteArrayInputStream(Files.readAllBytes(zip)), out));

        // 半成品必须被删掉
        assertThat(Files.exists(out.resolve("big.bin"))).isFalse();
    }

    @Test
    void tooManyEntriesThrowsBeforeWriting() throws Exception {
        Path zip = tempDir.resolve("many.zip");
        try (var zos = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (int i = 0; i <= ZipExtractorService.MAX_ENTRY_COUNT; i++) {
                zos.putNextEntry(new ZipEntry("f" + i + ".txt"));
                zos.write("x".getBytes());
                zos.closeEntry();
            }
        }

        Path out = tempDir.resolve("out3");
        assertThrows(ServerWebInputException.class,
            () -> extractor.extract(new ByteArrayInputStream(Files.readAllBytes(zip)), out));

        // 第 5001 个条目在写盘之前就被拒绝，磁盘上最多只有 5000 个文件
        try (var walk = Files.walk(out)) {
            assertThat(walk.filter(Files::isRegularFile).count())
                .isEqualTo(ZipExtractorService.MAX_ENTRY_COUNT);
        }
    }
}
