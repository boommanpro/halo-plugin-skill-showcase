package run.halo.skillshowcase.service;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class ZipStorageService {

    @Value("${halo.plugin.skill-showcase.storage-root:#{'${user.home}/.halo2/skill-showcase'}}")
    private String storageRoot;

    private Path root;

    @PostConstruct
    void init() throws IOException {
        root = Paths.get(storageRoot);
        Files.createDirectories(root);
        log.info("[skill-showcase] storage root = {}", root.toAbsolutePath());
    }

    public Path root() {
        return root;
    }

    public Path skillDir(String slug) {
        return root.resolve(slug);
    }

    public void deleteQuietly(Path p) {
        if (p == null || !Files.exists(p)) return;
        try {
            try (var paths = Files.walk(p)) {
                paths.sorted((a, b) -> b.getNameCount() - a.getNameCount())
                    .forEach(path -> {
                        try { Files.deleteIfExists(path); } catch (IOException ignored) {}
                    });
            }
        } catch (IOException e) {
            log.warn("[skill-showcase] failed to delete {}: {}", p, e.getMessage());
        }
    }

    /**
     * 用「旧目录改名备份 → 新目录就位 → 删备份」的方式替换目录内容；
     * 新目录就位失败时把备份挪回去恢复旧内容，避免旧内容先被删掉而丢失。
     */
    public void swapDir(Path newDir, Path targetDir) throws IOException {
        Path bakDir = targetDir.resolveSibling(
            targetDir.getFileName().toString() + ".bak-" + Long.toHexString(System.nanoTime()));
        boolean oldMoved = false;
        try {
            if (Files.exists(targetDir)) {
                Files.move(targetDir, bakDir);
                oldMoved = true;
            }
            Files.move(newDir, targetDir);
        } catch (IOException e) {
            // 新目录没有就位成功：恢复旧目录
            if (oldMoved && !Files.exists(targetDir) && Files.exists(bakDir)) {
                try {
                    Files.move(bakDir, targetDir);
                } catch (IOException restoreFailed) {
                    log.warn("[skill-showcase] failed to restore {}: {}",
                        bakDir, restoreFailed.getMessage());
                }
            }
            throw e;
        }
        deleteQuietly(bakDir);
    }
}