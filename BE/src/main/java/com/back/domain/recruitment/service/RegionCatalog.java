package com.back.domain.recruitment.service;

import com.back.domain.recruitment.dto.response.RegionOption;
import com.back.domain.recruitment.dto.response.RegionResponse;
import com.back.domain.recruitment.entity.Region;
import com.back.domain.recruitment.repository.RegionRepository;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 지역 목록. 마이그레이션으로만 바뀌므로 서버가 뜰 때 읽어 둔다. 배포 중에는 새 서버가 더한 지역을 옛 서버가 모를 수
 * 있으므로, 모르는 코드를 만나면 한 번 다시 읽는다.
 */
@Component
public class RegionCatalog {

    private final RegionRepository regionRepository;
    private volatile Map<String, Region> regions;

    public RegionCatalog(RegionRepository regionRepository) {
        this.regionRepository = regionRepository;
        this.regions = load();
    }

    private Map<String, Region> load() {
        Map<String, Region> loaded = new LinkedHashMap<>();
        regionRepository.findAllByOrderBySortOrder().forEach(region -> loaded.put(region.getCode(), region));
        return loaded;
    }

    /** 모르는 코드면 null. */
    private Region find(String code) {
        if (!regions.containsKey(code)) {
            regions = load();
        }
        return regions.get(code);
    }

    /** 새로 고를 수 있는 지역. 시·도 아래에 시·군·구가 들어 있다. */
    public List<RegionOption> options() {
        return optionsUnder(null);
    }

    /** 옛 공고는 지역이 없을 수 있다. 그러면 null. */
    public RegionResponse describe(String code) {
        if (code == null) {
            return null;
        }
        Region region = find(code);
        Region parent = regions.get(region.getParentCode());
        return new RegionResponse(code, parent == null ? region.getName() : parent.getName() + " " + region.getName());
    }

    /** 고를 수 없는 지역이면 거절한다. 이미 쓰던 지역은 그사이 폐지됐어도 그대로 둘 수 있다. */
    public void requireSelectable(String code, String current) {
        if (code.equals(current)) {
            return;
        }
        Region region = find(code);
        if (region == null || !region.isActive()) {
            throw new BusinessException(ErrorCode.REGION_NOT_AVAILABLE);
        }
    }

    /**
     * 이 지역을 찾는 사람에게 보여 줄 공고의 지역들. 시·도를 고르면 그 아래 시·군·구까지, 시·군·구를 고르면
     * 그곳을 포함하는 시·도 전체 공고까지다. 모르는 코드면 아무 공고도 맞지 않는다.
     */
    public Set<String> matching(String code) {
        Set<String> codes = new HashSet<>(Set.of(code));
        regions.values().stream().filter(region -> code.equals(region.getParentCode()))
                .forEach(region -> codes.add(region.getCode()));
        Region region = regions.get(code);
        if (region != null && region.getParentCode() != null) {
            codes.add(region.getParentCode());
        }
        return codes;
    }

    private List<RegionOption> optionsUnder(String parentCode) {
        return regions.values().stream()
                .filter(region -> region.isActive() && Objects.equals(region.getParentCode(), parentCode))
                .map(region -> new RegionOption(region.getCode(), region.getName(), optionsUnder(region.getCode())))
                .toList();
    }
}
