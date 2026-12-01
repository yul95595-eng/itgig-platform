package com.itgig.init;

import com.itgig.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Random;

/**
 * 演示静态资源初始化（SPEC §11.2 / §6.9）。
 * <p>
 * 资源点体系要求充值面板展示「平台微信收款码」，但毕业设计仓库不应携带任何真实收款码，
 * 也不能要求评审老师先手动上传图片才能看到完整流程。因此启动时在上传目录幂等生成一张
 * <b>明显是占位用途</b>的演示收款码 PNG：图案为程序生成的类二维码点阵 + 明确的
 * "DEMO ONLY / NOT A REAL QR CODE" 英文标注，扫码不会指向任何真实收款主体。
 * <p>
 * 设计约束：
 * 1) 幂等——文件已存在（含管理员上传真实收款码后同名覆盖）则不再生成；
 * 2) 失败不阻断启动——图像生成属于演示增强，异常只告警，前端有占位兜底；
 * 3) 文字仅用 ASCII，避免无中文字体的运行环境渲染成方块；
 * 4) 点阵使用固定随机种子，保证每次生成的图案一致，便于截图复现。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoAssetInitializer implements ApplicationRunner {

    /** 演示收款码文件名（落在 app.upload.dir 下，经 /api/uploads/** 静态映射对外可访问） */
    public static final String DEMO_QR_FILE_NAME = "wechat-qr-demo.png";

    /** 演示收款码访问 URL：相对路径，开发态经 Vite /api 代理、生产态同源均可加载 */
    public static final String DEMO_QR_URL = "/api/uploads/" + DEMO_QR_FILE_NAME;

    private static final int SIZE = 520;
    /** 固定种子：图案可复现 */
    private static final long QR_SEED = 20261011L;

    private final AppProperties props;

    @Override
    public void run(ApplicationArguments args) {
        try {
            Path dir = Paths.get(props.getUpload().getDir()).toAbsolutePath().normalize();
            Files.createDirectories(dir);
            Path target = dir.resolve(DEMO_QR_FILE_NAME);
            if (Files.exists(target)) {
                log.info("[DemoAsset] 演示收款码已存在，跳过生成: {}", target);
                return;
            }
            writePng(target);
            log.info("[DemoAsset] 已生成演示收款码: {} (访问路径 {})", target, DEMO_QR_URL);
        } catch (RuntimeException | IOException e) {
            // 不阻断启动：前端收款码区域有「尚未上传收款码」占位兜底
            log.warn("[DemoAsset] 演示收款码生成失败，充值面板将显示占位提示: {}", e.getMessage());
        }
    }

    private void writePng(Path target) throws IOException {
        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            // 背景
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, SIZE, SIZE);

            // 顶部品牌条（仿微信绿，仅作视觉识别，不含任何真实主体信息）
            g.setColor(new Color(0x07, 0xC1, 0x60));
            g.fillRect(0, 0, SIZE, 64);
            g.setColor(Color.WHITE);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
            g.drawString("WECHAT PAY", 24, 41);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
            g.drawString("(DEMO)", SIZE - 82, 41);

            drawQrMatrix(g);

            // 底部提示：明确这是毕业设计沙箱占位图
            g.setColor(new Color(0xB4, 0x53, 0x09));
            g.fillRect(0, SIZE - 58, SIZE, 58);
            g.setColor(Color.WHITE);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
            g.drawString("DEMO ONLY - NOT A REAL QR CODE", 78, SIZE - 23);
        } finally {
            g.dispose();
        }
        if (!ImageIO.write(img, "png", target.toFile())) {
            throw new IOException("ImageIO 不支持 png 编码");
        }
    }

    /**
     * 绘制类二维码点阵：三个定位角 + 固定种子随机模块 + 中心留白徽标。
     * 仅用于视觉占位，无法被任何扫码器解析出内容。
     */
    private void drawQrMatrix(Graphics2D g) {
        final int modules = 25;
        final int origin = 60;
        final int cell = 16;
        final int grid = modules * cell;

        g.setColor(new Color(0x11, 0x11, 0x11));
        g.setStroke(new BasicStroke(2f));
        g.drawRect(origin - 8, origin - 8, grid + 16, grid + 16);

        Random rnd = new Random(QR_SEED);
        for (int r = 0; r < modules; r++) {
            for (int c = 0; c < modules; c++) {
                if (isFinderArea(r, c) || isCenterArea(r, c, modules)) {
                    continue;
                }
                if (rnd.nextBoolean()) {
                    g.fillRect(origin + c * cell, origin + r * cell, cell, cell);
                }
            }
        }

        drawFinder(g, origin, origin, cell);
        drawFinder(g, origin + (modules - 7) * cell, origin, cell);
        drawFinder(g, origin, origin + (modules - 7) * cell, cell);

        // 中心徽标：白底 + 绿色圆点，替代真实 logo
        int cx = origin + grid / 2;
        int cy = origin + grid / 2;
        g.setColor(Color.WHITE);
        g.fillRect(cx - 40, cy - 40, 80, 80);
        g.setColor(new Color(0x07, 0xC1, 0x60));
        g.fillOval(cx - 26, cy - 26, 52, 52);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        g.drawString("IT", cx - 11, cy + 7);
    }

    private boolean isFinderArea(int r, int c) {
        boolean topRow = r < 8;
        boolean bottomRow = r >= 25 - 8;
        boolean leftCol = c < 8;
        boolean rightCol = c >= 25 - 8;
        return (topRow && leftCol) || (topRow && rightCol) || (bottomRow && leftCol);
    }

    private boolean isCenterArea(int r, int c, int modules) {
        int mid = modules / 2;
        return Math.abs(r - mid) <= 2 && Math.abs(c - mid) <= 2;
    }

    private void drawFinder(Graphics2D g, int x, int y, int cell) {
        g.setColor(new Color(0x11, 0x11, 0x11));
        g.fillRect(x, y, 7 * cell, 7 * cell);
        g.setColor(Color.WHITE);
        g.fillRect(x + cell, y + cell, 5 * cell, 5 * cell);
        g.setColor(new Color(0x11, 0x11, 0x11));
        g.fillRect(x + 2 * cell, y + 2 * cell, 3 * cell, 3 * cell);
    }
}
