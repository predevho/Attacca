package com.back.domain.report.dto.response;

import com.back.domain.report.dto.ReportedContent;

public enum ReportCaseState {
    VISIBLE,
    HIDDEN,
    DELETED;

    static ReportCaseState of(ReportedContent content) {
        if (content.deleted()) {
            return DELETED;
        }
        return content.hidden() ? HIDDEN : VISIBLE;
    }
}
