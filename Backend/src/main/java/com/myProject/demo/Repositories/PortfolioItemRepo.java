package com.myProject.demo.Repositories;

import com.myProject.demo.Models.PortfolioItem;
import io.lettuce.core.dynamic.annotation.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PortfolioItemRepo  extends JpaRepository<PortfolioItem, Long> {
    List<PortfolioItem> findByPortfolioId(Long portfolioId);
    Optional<PortfolioItem> findByPortfolioIdAndAssetName(long portfolioId, String assetName);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
 SELECT p FROM PortfolioItem p
    WHERE p.portfolio.id = :portfolioId
    AND p.asset.id = :assetId
    """)
    Optional<PortfolioItem> findForUpdate(
            @Param("portfolioId") Long portfolioId,
            @Param("assetId") Long assetId
    );


    long countByPortfolioIdAndAssetId(Long portfolioId, Long assetId);
}
