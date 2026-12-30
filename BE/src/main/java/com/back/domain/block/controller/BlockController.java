package com.back.domain.block.controller;

import com.back.domain.block.dto.BlockStateResponse;
import com.back.domain.block.service.BlockQueryService;
import com.back.domain.block.service.BlockService;
import com.back.domain.member.dto.MemberDisplay;
import com.back.global.common.ApiResponse;
import com.back.global.common.CursorPage;
import com.back.global.common.PageRequestPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 차단 API. 모두 인증이 필요하다. 상대가 나를 차단했는지는 알려 주지 않는다. */
@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
public class BlockController {

    private final BlockService blockService;
    private final BlockQueryService blockQueryService;

    @GetMapping("/{memberId}/block")
    public ApiResponse<BlockStateResponse> state(@AuthenticationPrincipal Long me, @PathVariable Long memberId) {
        return ApiResponse.success(new BlockStateResponse(blockQueryService.hasBlocked(me, memberId)));
    }

    @PutMapping("/{memberId}/block")
    public ApiResponse<BlockStateResponse> block(@AuthenticationPrincipal Long me, @PathVariable Long memberId) {
        blockService.block(me, memberId);
        return ApiResponse.success(new BlockStateResponse(true));
    }

    @DeleteMapping("/{memberId}/block")
    public ApiResponse<BlockStateResponse> unblock(@AuthenticationPrincipal Long me, @PathVariable Long memberId) {
        blockService.unblock(me, memberId);
        return ApiResponse.success(new BlockStateResponse(false));
    }

    @GetMapping("/me/blocks")
    public ApiResponse<CursorPage<MemberDisplay, Long>> blocks(@AuthenticationPrincipal Long me,
            @RequestParam(required = false) Long cursor, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(blockService.getBlocks(me, cursor, PageRequestPolicy.size(size)));
    }
}
