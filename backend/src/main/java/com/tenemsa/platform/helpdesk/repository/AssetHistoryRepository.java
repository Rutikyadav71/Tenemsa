package com.tenemsa.platform.helpdesk.repository;

import com.tenemsa.platform.helpdesk.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AssetHistoryRepository extends JpaRepository<AssetHistory, Long> {
    List<AssetHistory> findTop50ByCompanyIdAndAssetIdOrderByIdDesc(Long companyId, Long assetId);
}
