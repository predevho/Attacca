package com.back.domain.recruitment.repository;

import com.back.domain.recruitment.entity.Region;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegionRepository extends JpaRepository<Region, String> {

    List<Region> findAllByOrderBySortOrder();
}
