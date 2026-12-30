package com.back.domain.report.service;

import com.back.domain.report.entity.ReportTargetType;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 종류에 맞는 {@link ReportTarget}을 찾는다. */
@Component
class ReportTargets {

    private final Map<ReportTargetType, ReportTarget> targets;

    ReportTargets(List<ReportTarget> targets) {
        this.targets = targets.stream().collect(Collectors.toMap(ReportTarget::type, Function.identity()));
    }

    Collection<ReportTarget> all() {
        return targets.values();
    }

    ReportTarget of(ReportTargetType type) {
        return targets.get(type);
    }
}
