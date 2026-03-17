package com.example.lungbackend.chat;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Generates context-aware explanations for lung scan predictions.
 * <p>
 * This service builds structured natural-language explanations
 * from scan results, detection lists, and user questions.
 * It would integrate with an LLM in a production deployment.
 */
@Service
public class ChatExplainService {

    private static final Logger log = LoggerFactory.getLogger(ChatExplainService.class);

    public ChatExplainResponse explain(ChatExplainRequest request) {
        String question = request.question() == null ? "" : request.question().trim().toLowerCase(Locale.ROOT);
        String prediction = request.prediction() == null ? "NO_FINDING" : request.prediction();
        double confidence = request.confidence() != null ? request.confidence() : 0.0;
        List<ChatExplainRequest.DetectionSummary> detections = request.detections() == null ? List.of() : request.detections();
        String riskLevel = riskLevel(confidence);
        int detCount = detections.size();

        log.info("Explain request — question='{}', prediction='{}', confidence={}, detections={}",
                question, prediction, confidence, detCount);

        String answer;

        if (question.contains("why") || question.contains("explain") || question.contains("reason")) {
            answer = explainWhy(prediction, confidence, riskLevel, detections);
        } else if (question.contains("where") || question.contains("region") || question.contains("location") || question.contains("area")) {
            answer = explainWhere(prediction, detections);
        } else if (question.contains("confidence") || question.contains("score") || question.contains("accuracy")) {
            answer = explainConfidence(prediction, confidence, riskLevel, detections);
        } else if (question.contains("heatmap") || question.contains("grad-cam") || question.contains("gradcam")) {
            answer = explainHeatmap(prediction, detections);
        } else if (question.contains("compare") || question.contains("difference")) {
            answer = "To compare scans, upload multiple images and ask about differences. The system tracks all scans in your session and can highlight changes in detection count, confidence, and region locations.";
        } else if (question.contains("summary") || question.contains("summarize") || question.contains("plain")) {
            answer = summarize(prediction, confidence, riskLevel, detections);
        } else {
            answer = generalHelp(prediction, confidence, riskLevel, detections);
        }

        return new ChatExplainResponse(answer, prediction, riskLevel, detCount);
    }

    private String explainWhy(String prediction, double confidence, String riskLevel,
                              List<ChatExplainRequest.DetectionSummary> detections) {
        if (detections.isEmpty()) {
            return String.format(
                "The AI model analyzed this lung scan and found no suspicious regions. " +
                "Prediction: %s. This means the model did not detect patterns consistent with " +
                "common lung pathologies. However, AI analysis is supplementary — clinical " +
                "evaluation by a qualified radiologist is essential.",
                prediction
            );
        }

        ChatExplainRequest.DetectionSummary top = topDetection(detections);
        String topClass = top.className() != null ? top.className() : prediction;
        double topConf = top.confidence() != null ? top.confidence() : confidence;

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("**Prediction: %s** (confidence: %.1f%%, risk: %s)\n\n", prediction, topConf * 100, riskLevel));
        sb.append("**Why this prediction?**\n\n");
        sb.append(String.format("The YOLOv8 detection model identified %d suspicious region(s) in the scan. ", detections.size()));
        sb.append(String.format("The highest-confidence finding is **%s** at **%.1f%%** confidence.\n\n", topClass, topConf * 100));
        sb.append("**Evidence sources:**\n");
        sb.append("• Detection model output with bounding box coordinates\n");
        sb.append("• Grad-CAM heatmap showing model attention regions\n");
        sb.append("• Region shape and margin analysis\n\n");

        if (topConf >= 0.75) {
            sb.append("⚠️ **High confidence detection** — Further investigation recommended based on Fleischner Society guidelines.\n\n");
        } else if (topConf >= 0.5) {
            sb.append("⚡ **Moderate confidence** — Follow-up imaging may be appropriate.\n\n");
        } else {
            sb.append("ℹ️ **Low confidence** — Finding may be incidental. Clinical correlation advised.\n\n");
        }

        sb.append("*AI-assisted analysis only. Final evaluation must be performed by a qualified medical professional.*");
        return sb.toString();
    }

    private String explainWhere(String prediction, List<ChatExplainRequest.DetectionSummary> detections) {
        if (detections.isEmpty()) {
            return "No suspicious regions were detected in this scan. The model found no areas " +
                   "requiring attention. If symptoms persist, clinical examination is recommended.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("**%d suspicious region(s) identified:**\n\n", detections.size()));

        for (int i = 0; i < detections.size(); i++) {
            ChatExplainRequest.DetectionSummary det = detections.get(i);
            String cls = det.className() != null ? det.className() : "Unknown";
            double conf = det.confidence() != null ? det.confidence() : 0;
            String bboxStr = det.bbox() != null
                    ? det.bbox().stream().map(v -> String.valueOf(Math.round(v))).collect(Collectors.joining(", "))
                    : "N/A";
            sb.append(String.format("**Region %d:** %s — %.1f%% confidence\n", i + 1, cls, conf * 100));
            sb.append(String.format("• Bounding box: [%s]\n", bboxStr));
            sb.append(String.format("• Risk: %s\n\n", riskLevel(conf)));
        }

        sb.append("Open the **Analysis Workspace** to visually inspect bounding boxes and Grad-CAM heatmap overlay.");
        return sb.toString();
    }

    private String explainConfidence(String prediction, double confidence, String riskLevel,
                                     List<ChatExplainRequest.DetectionSummary> detections) {
        if (detections.isEmpty()) {
            return String.format(
                "**Prediction:** %s\n**Confidence:** %.1f%%\n**Risk Level:** %s\n\n" +
                "No detections found. The 0%% confidence indicates the model did not find any " +
                "suspicious patterns in this scan.",
                prediction, confidence * 100, riskLevel
            );
        }

        ChatExplainRequest.DetectionSummary top = topDetection(detections);
        double topConf = top.confidence() != null ? top.confidence() : confidence;
        double avgConf = detections.stream()
                .mapToDouble(d -> d.confidence() != null ? d.confidence() : 0)
                .average().orElse(0);

        return String.format(
            "**Confidence Breakdown:**\n\n" +
            "• **Prediction:** %s\n" +
            "• **Top confidence:** %.1f%% (%s)\n" +
            "• **Average confidence:** %.1f%%\n" +
            "• **Number of regions:** %d\n" +
            "• **Risk level:** %s\n\n" +
            "Confidence reflects how certain the model is about each detection. " +
            "Values above 75%% indicate high certainty; below 50%% suggests low certainty. " +
            "Always correlate with clinical findings.",
            prediction, topConf * 100, top.className(), avgConf * 100, detections.size(), riskLevel
        );
    }

    private String explainHeatmap(String prediction, List<ChatExplainRequest.DetectionSummary> detections) {
        return String.format(
            "**Grad-CAM Heatmap Explanation:**\n\n" +
            "The heatmap visualizes where the AI model focused its attention during analysis. " +
            "Warmer colors (red/yellow) indicate higher model activation — areas the model " +
            "considers most relevant for its prediction.\n\n" +
            "• **Prediction:** %s\n" +
            "• **Detections:** %d region(s)\n\n" +
            "**Interpretation:**\n" +
            "• Red zones = highest model attention\n" +
            "• Yellow/green zones = moderate attention\n" +
            "• Blue zones = low attention\n\n" +
            "The heatmap is generated by applying Gaussian blur over detection bounding boxes, " +
            "weighted by confidence scores. This provides a visual explanation of *where* the " +
            "model sees potential abnormalities.\n\n" +
            "Open the **Analysis Workspace** and toggle the Grad-CAM overlay for interactive inspection.",
            prediction, detections.size()
        );
    }

    private String summarize(String prediction, double confidence, String riskLevel,
                             List<ChatExplainRequest.DetectionSummary> detections) {
        if (detections.isEmpty()) {
            return String.format(
                "**Scan Summary:**\n\n" +
                "Prediction: %s — No suspicious regions detected.\n" +
                "The AI model found no patterns consistent with common lung diseases. " +
                "Professional review is still recommended.",
                prediction
            );
        }

        String classList = detections.stream()
                .map(d -> d.className() != null ? d.className() : "Unknown")
                .distinct()
                .collect(Collectors.joining(", "));

        ChatExplainRequest.DetectionSummary top = topDetection(detections);
        double topConf = top.confidence() != null ? top.confidence() : confidence;

        return String.format(
            "**Scan Summary:**\n\n" +
            "• **Prediction:** %s\n" +
            "• **Detections:** %d suspicious region(s)\n" +
            "• **Findings:** %s\n" +
            "• **Top confidence:** %.1f%%\n" +
            "• **Risk level:** %s\n\n" +
            "The AI model identified areas of concern. Review the Analysis Workspace " +
            "for bounding boxes and Grad-CAM overlay. " +
            "AI-assisted analysis only — clinical evaluation required.",
            prediction, detections.size(), classList, topConf * 100, riskLevel
        );
    }

    private String generalHelp(String prediction, double confidence, String riskLevel,
                               List<ChatExplainRequest.DetectionSummary> detections) {
        StringBuilder sb = new StringBuilder();

        if (prediction != null && !prediction.equals("NO_FINDING") && !detections.isEmpty()) {
            sb.append(String.format("**Current scan:** %s (%.1f%%, %s risk, %d region(s))\n\n",
                    prediction, confidence * 100, riskLevel, detections.size()));
        }

        sb.append("I can help you understand scan results. Try asking:\n\n");
        sb.append("• **\"Why this prediction?\"** — Explains the reasoning behind the AI result\n");
        sb.append("• **\"Where is the problem?\"** — Shows suspicious region locations and details\n");
        sb.append("• **\"Explain the confidence\"** — Breaks down confidence scores\n");
        sb.append("• **\"What does the heatmap show?\"** — Explains the Grad-CAM visualization\n");
        sb.append("• **\"Summarize the scan\"** — Plain-language summary of findings\n");
        sb.append("• **\"Compare scans\"** — Compare multiple uploaded scans\n\n");
        sb.append("You can also upload a new scan using the paperclip button or drag-and-drop.");

        return sb.toString();
    }

    private ChatExplainRequest.DetectionSummary topDetection(List<ChatExplainRequest.DetectionSummary> detections) {
        return detections.stream()
                .reduce((a, b) -> {
                    double ca = a.confidence() != null ? a.confidence() : 0;
                    double cb = b.confidence() != null ? b.confidence() : 0;
                    return cb > ca ? b : a;
                })
                .orElse(detections.get(0));
    }

    private String riskLevel(double confidence) {
        if (confidence >= 0.75) return "High";
        if (confidence >= 0.50) return "Moderate";
        return "Low";
    }
}
