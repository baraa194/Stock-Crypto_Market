package com.myProject.demo.Models;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(
        name = "portfolio_item",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_portfolio_asset",
                        columnNames = {"portfolio_id", "asset_id"})}
)
public class PortfolioItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private BigDecimal quantity;
    @Column(nullable = false)
    private BigDecimal average_buy_price;
    private LocalDateTime updated_at;
    private BigDecimal reservedQuantity;
    @ManyToOne
    @JoinColumn(name="portfolio_id")
    private Portfolio portfolio;
    @ManyToOne
    @JoinColumn(name="asset_id")
    private Asset asset;
}
