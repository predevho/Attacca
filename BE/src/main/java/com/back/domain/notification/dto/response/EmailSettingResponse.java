package com.back.domain.notification.dto.response;

import com.back.domain.notification.entity.EmailTopic;

public record EmailSettingResponse(EmailTopic topic, boolean enabled) {
}
