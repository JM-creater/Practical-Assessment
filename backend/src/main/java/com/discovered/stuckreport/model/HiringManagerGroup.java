package com.discovered.stuckreport.model;

import java.util.List;

public record HiringManagerGroup(
        String hiringManager,
        boolean unassigned,
        int stuckCount,
        List<StuckCandidate> candidates,
        String emailSubject,
        String emailDraft
) {
}
