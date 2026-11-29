package com.myProject.demo;

import com.myProject.demo.Enums.AssetType;
import com.myProject.demo.Enums.OrderType;
import com.myProject.demo.Enums.TradeType;
import com.myProject.demo.Models.*;
import com.myProject.demo.Repositories.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class TestDataFactory {
    private final UserRepo userRepo;
    private final WalletRepo walletRepo;
    private final PortfolioRepo portfolioRepo;
    private final AssetRepo assetRepo;
    private final OrderRepo orderRepo;

    public User createUser() {

        String uniqueId = UUID.randomUUID().toString();

        User user = new User();

        user.setUsername("test_" + uniqueId);
        user.setEmail(uniqueId + "@test.local");
        user.setPassword("test-password");
        user.setAddress("Test Address");

        return userRepo.saveAndFlush(user);
    }

    public Wallet createWallet(
            User user,
            BigDecimal balance,
            BigDecimal reservedBalance) {

        Wallet wallet = new Wallet();

        wallet.setUser(user);
        wallet.setBalance(balance);
        wallet.setReservedBalance(reservedBalance);
        wallet.setCurrency("USD");

        return walletRepo.saveAndFlush(wallet);
    }
    public Portfolio createPortfolio(User user) {

        Portfolio portfolio = new Portfolio();

        portfolio.setUser(user);
        portfolio.setTotalPNL(BigDecimal.ZERO);
        portfolio.setPortfolioItems(new ArrayList<>());

        return portfolioRepo.saveAndFlush(portfolio);
    }
    public Asset createAsset(
            String name,
            String symbol,
            BigDecimal price) {

        Asset asset = new Asset();

        asset.setName(name);
        asset.setSymbol(symbol);
        asset.setType(AssetType.CRYPTO);
        asset.setCurrentPrice(price);

        return assetRepo.saveAndFlush(asset);
    }
    public Order createBuyOrder(
            User user,
            Portfolio portfolio,
            Asset asset,
            BigDecimal targetPrice,
            BigDecimal quantity) {

        Order order = new Order();

        order.setUser(user);
        order.setPortfolio(portfolio);
        order.setAsset(asset);
        order.setType(TradeType.BUY);
        order.setOrderType(OrderType.LIMIT);
        order.setTargetPrice(targetPrice);
        order.setQuantity(quantity);

        return orderRepo.saveAndFlush(order);
    }
}
