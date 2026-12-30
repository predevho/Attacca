package com.back.domain.block.dto;

/** 내가 차단했는지. 상대가 나를 차단했는지는 담지 않는다. */
public record BlockStateResponse(boolean blocked) {
}
