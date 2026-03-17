package com.example.lungbackend;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

@Component
public class AiEngineStarter implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AiEngineStarter.class);

    @Value("${ai-engine.path:ai-engine}")
    private String aiEnginePath;

    @Value("${ai-engine.port:8000}")
    private int aiEnginePort;

    @Value("${ai-engine.auto-start:true}")
    private boolean autoStart;

    private Process aiProcess;

    @Override
    public void run(String... args) {
        if (!autoStart) {
            log.info("AI engine auto-start disabled.");
            return;
        }

        try {
            // Resolve ai-engine directory relative to working directory
            File engineDir = new File(aiEnginePath).getAbsoluteFile();
            if (!engineDir.exists()) {
                // Try relative to the project root (parent of target)
                File projectRoot = new File(System.getProperty("user.dir"));
                engineDir = new File(projectRoot, aiEnginePath).getAbsoluteFile();
            }

            if (!new File(engineDir, "main.py").exists()) {
                log.warn("AI engine main.py not found at {}. Skipping auto-start.", engineDir);
                return;
            }

            log.info("Starting AI engine from: {}", engineDir);

            ProcessBuilder pb = new ProcessBuilder(
                    "python", "-m", "uvicorn", "main:app",
                    "--host", "0.0.0.0",
                    "--port", String.valueOf(aiEnginePort)
            );
            pb.directory(engineDir);
            pb.redirectErrorStream(true);

            aiProcess = pb.start();

            // Log AI engine output in a background thread
            Thread logThread = new Thread(() -> {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(aiProcess.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        log.info("[AI Engine] {}", line);
                    }
                } catch (Exception e) {
                    // Process ended
                }
            }, "ai-engine-log");
            logThread.setDaemon(true);
            logThread.start();

            // Wait briefly and check if process is still alive
            Thread.sleep(2000);
            if (aiProcess.isAlive()) {
                log.info("AI engine started successfully on port {}", aiEnginePort);
            } else {
                log.error("AI engine process exited with code: {}", aiProcess.exitValue());
            }

        } catch (Exception e) {
            log.error("Failed to start AI engine: {}", e.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        if (aiProcess != null && aiProcess.isAlive()) {
            log.info("Shutting down AI engine...");
            aiProcess.descendants().forEach(ProcessHandle::destroy);
            aiProcess.destroy();
            try {
                if (!aiProcess.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) {
                    aiProcess.destroyForcibly();
                }
            } catch (InterruptedException e) {
                aiProcess.destroyForcibly();
            }
            log.info("AI engine stopped.");
        }
    }
}
