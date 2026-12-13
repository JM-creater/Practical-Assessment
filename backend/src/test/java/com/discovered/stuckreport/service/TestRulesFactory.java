package com.discovered.stuckreport.service;

import com.discovered.stuckreport.config.StuckRulesProperties;

import java.util.List;

final class TestRulesFactory {
    private TestRulesFactory() {
    }

    static StuckRulesProperties defaultRules() {
        StuckRulesProperties props = new StuckRulesProperties();
        props.setDefaultThresholdDays(7);
        props.setUnassignedLabel("Unassigned");
        props.setTerminalFunnelRank(100);
        props.setTerminalStatuses(List.of("Rejected", "Hired", "Withdrawn", "Declined", "Disqualified"));
        props.setThresholds(List.of(
                rule("New candidate", 3, 1, "New candidate unreviewed for %d days (threshold: >%d days)", "Review application"),
                rule("Send Assessment", 3, 2, "Assessment sent %d days ago (threshold: >%d days)", "Follow up on assessment"),
                rule("Assessment Completed", 3, 3, "Finished assessment %d days ago (threshold: >%d days)", "Call candidate"),
                rule("Interview Requested", 5, 4, "Invited %d days ago, never booked (threshold: >%d days)", "Follow up to book"),
                rule("Interview Scheduled", 7, 5, "In Interview Scheduled for %d days (threshold: >%d days)", "Confirm outcome"),
                rule("Offer Sent", 7, 6, "Offer pending for %d days (threshold: >%d days)", "Follow up on offer")
        ));
        return props;
    }

    private static StuckRulesProperties.StatusRule rule(
            String status, int days, int rank, String reason, String action
    ) {
        StuckRulesProperties.StatusRule r = new StuckRulesProperties.StatusRule();
        r.setStatus(status);
        r.setDays(days);
        r.setFunnelRank(rank);
        r.setReasonTemplate(reason);
        r.setNextAction(action);
        return r;
    }
}
