package com.discovered.stuckreport.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@ConfigurationProperties(prefix = "stuck-rules")
public class StuckRulesProperties {

    private int defaultThresholdDays = 7;
    private String unassignedLabel = "Unassigned";
    private List<StatusRule> thresholds = new ArrayList<>();
    private List<String> terminalStatuses = new ArrayList<>();
    private int terminalFunnelRank = 100;

    public int getDefaultThresholdDays() {
        return defaultThresholdDays;
    }

    public void setDefaultThresholdDays(int defaultThresholdDays) {
        this.defaultThresholdDays = defaultThresholdDays;
    }

    public String getUnassignedLabel() {
        return unassignedLabel;
    }

    public void setUnassignedLabel(String unassignedLabel) {
        this.unassignedLabel = unassignedLabel;
    }

    public List<StatusRule> getThresholds() {
        return thresholds;
    }

    public void setThresholds(List<StatusRule> thresholds) {
        this.thresholds = thresholds != null ? thresholds : new ArrayList<>();
    }

    public List<String> getTerminalStatuses() {
        return terminalStatuses;
    }

    public void setTerminalStatuses(List<String> terminalStatuses) {
        this.terminalStatuses = terminalStatuses != null ? terminalStatuses : new ArrayList<>();
    }

    public int getTerminalFunnelRank() {
        return terminalFunnelRank;
    }

    public void setTerminalFunnelRank(int terminalFunnelRank) {
        this.terminalFunnelRank = terminalFunnelRank;
    }

    public boolean isTerminalStatus(String status) {
        if (status == null || status.isBlank()) {
            return false;
        }
        String norm = normalizeKey(status);
        return terminalStatuses.stream().anyMatch(ts -> normalizeKey(ts).equals(norm));
    }

    public Optional<StatusRule> findRule(String status) {
        if (status == null || status.isBlank()) {
            return Optional.empty();
        }
        String norm = normalizeKey(status);
        return thresholds.stream()
                .filter(r -> normalizeKey(r.getStatus()).equals(norm))
                .findFirst();
    }

    public int getFunnelRank(String status) {
        if (status == null || status.isBlank()) {
            return 0;
        }
        if (isTerminalStatus(status)) {
            return terminalFunnelRank;
        }
        return findRule(status).map(StatusRule::getFunnelRank).orElse(0);
    }

    public Map<String, Integer> getThresholdsMap() {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (StatusRule rule : thresholds) {
            map.put(rule.getStatus(), rule.getDays());
        }
        return map;
    }

    private static String normalizeKey(String value) {
        return value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public static class StatusRule {
        private String status;
        private int days;
        private int funnelRank;
        private String reasonTemplate;
        private String nextAction;

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public int getDays() {
            return days;
        }

        public void setDays(int days) {
            this.days = days;
        }

        public int getFunnelRank() {
            return funnelRank;
        }

        public void setFunnelRank(int funnelRank) {
            this.funnelRank = funnelRank;
        }

        public String getReasonTemplate() {
            return reasonTemplate;
        }

        public void setReasonTemplate(String reasonTemplate) {
            this.reasonTemplate = reasonTemplate;
        }

        public String getNextAction() {
            return nextAction;
        }

        public void setNextAction(String nextAction) {
            this.nextAction = nextAction;
        }
    }
}
