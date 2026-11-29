package com.myProject.demo.integrationtest;

import com.myProject.demo.BaseIntegrationTest;
import com.myProject.demo.DTO.BuyTradeRequest;
import com.myProject.demo.DTO.OrderRequest;
import com.myProject.demo.DTO.SellTradeRequest;
import com.myProject.demo.Enums.OrderType;
import com.myProject.demo.Enums.TradeType;
import com.myProject.demo.Exceptions.InsufficientFundsException;
import com.myProject.demo.Exceptions.InvalidTradeQuantityException;
import com.myProject.demo.Models.*;
import com.myProject.demo.Repositories.OrderRepo;
import com.myProject.demo.Repositories.PortfolioItemRepo;
import com.myProject.demo.Repositories.TradeRepo;
import com.myProject.demo.Repositories.WalletRepo;
import com.myProject.demo.Services.OrderService;
import com.myProject.demo.Services.TradeService;
import com.myProject.demo.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

public class TradeConcurrencyIT extends BaseIntegrationTest {
    @Autowired
    private TradeService tradeService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private TestDataFactory factory;

    @Autowired
    private WalletRepo walletRepo;

    @Autowired
    private PortfolioItemRepo portfolioItemRepo;

    @Autowired
    private TradeRepo tradeRepo;
    @Autowired
    private OrderRepo orderRepo;

    @Test
    void shouldExecuteConcurrentBuyTradesWithoutLostUpdate() throws InterruptedException,ExecutionException, TimeoutException{
        User user = factory.createUser();

        Wallet wallet = factory.createWallet(
                user,
                new BigDecimal("1000"),
                BigDecimal.ZERO
        );

        Portfolio portfolio = factory.createPortfolio(user);

        Asset asset = factory.createAsset(
                "Bitcoin",
                "BTC",
                new BigDecimal("100")
        );

        PortfolioItem item = new PortfolioItem();
        item.setPortfolio(portfolio);
        item.setAsset(asset);
        item.setQuantity(new BigDecimal("5"));
        item.setReservedQuantity(BigDecimal.ZERO);
        item.setAverage_buy_price(new BigDecimal("100"));
        item.setUpdated_at(LocalDateTime.now());

        portfolioItemRepo.saveAndFlush(item);

        // First BUY request
        BuyTradeRequest request1 = new BuyTradeRequest();
        request1.setUsername(user.getUsername());
        request1.setPortfolioId(portfolio.getId());
        request1.setAssetName(asset.getName());
        request1.setQuantity(new BigDecimal("2"));
        request1.setFromOrder(false);

        // Second BUY request
        BuyTradeRequest request2 = new BuyTradeRequest();
        request2.setUsername(user.getUsername());
        request2.setPortfolioId(portfolio.getId());
        request2.setAssetName(asset.getName());
        request2.setQuantity(new BigDecimal("3"));
        request2.setFromOrder(false);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready=new CountDownLatch(2);
        CountDownLatch start=new CountDownLatch(1);

        Future<?> future1=executor.submit(()->{

            ready.countDown();
            start.await();

            tradeService.CreateBuyingTrade(request1);
            return null;

        });

        Future<?> future2=executor.submit(()->{

            ready.countDown();
            start.await();

            tradeService.CreateBuyingTrade(request2);
            return null;

        });

        try{
            assertTrue(ready.await(10,TimeUnit.SECONDS));
            start.countDown();

            future1.get(30, TimeUnit.SECONDS);
            future2.get(30, TimeUnit.SECONDS);

        }finally {
            start.countDown();
            executor.shutdownNow();
        }
        Wallet walletAfterBuy=walletRepo.findByUserUsername(user.getUsername());


        PortfolioItem itemAfterBuy = portfolioItemRepo
                .findByPortfolioIdAndAssetName(portfolio.getId(), asset.getName()).orElseThrow();


        assertEquals(    0, new BigDecimal("500")
                .compareTo(walletAfterBuy.getBalance())) ;
        assertEquals(0, BigDecimal.ZERO
                .compareTo(walletAfterBuy.getReservedBalance()));

        assertEquals(0, new BigDecimal("10").compareTo(itemAfterBuy.getQuantity()));

        assertEquals(0, new BigDecimal("100")
                .compareTo(itemAfterBuy.getAverage_buy_price()));

        assertEquals(1L,
                portfolioItemRepo.countByPortfolioIdAndAssetId(portfolio.getId(), asset.getId()));













    }

    @Test
    void shouldPreventOversellingWhenTwoSellTradesExecuteConcurrently()
            throws InterruptedException, ExecutionException, TimeoutException {

        User user = factory.createUser();

        Wallet wallet = factory.createWallet(
                user,
                new BigDecimal("1000"),
                BigDecimal.ZERO
        );

        Portfolio portfolio = factory.createPortfolio(user);

        Asset asset = factory.createAsset
                ("Bitcoin", "BTC", new BigDecimal("100"));

        PortfolioItem item = new PortfolioItem();
        item.setPortfolio(portfolio);
        item.setAsset(asset);
        item.setQuantity(new BigDecimal("10"));
        item.setReservedQuantity(BigDecimal.ZERO);
        item.setAverage_buy_price(new BigDecimal("100"));
        item.setUpdated_at(LocalDateTime.now());

        portfolioItemRepo.saveAndFlush(item);

        SellTradeRequest request1 = new SellTradeRequest();
        request1.setUsername(user.getUsername());
        request1.setPortfolioId(portfolio.getId());
        request1.setAssetName(asset.getName());
        request1.setQuantity(new BigDecimal("8"));
        request1.setPrice_at_trade(new BigDecimal("100"));
        request1.setFromOrder(false);

        SellTradeRequest request2 = new SellTradeRequest();
        request2.setUsername(user.getUsername());
        request2.setPortfolioId(portfolio.getId());
        request2.setAssetName(asset.getName());
        request2.setQuantity(new BigDecimal("8"));
        request2.setPrice_at_trade(new BigDecimal("100"));
        request2.setFromOrder(false);


        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Future<Boolean> future1 = executor.submit(() -> {
            ready.countDown();
            start.await();

            try {
                tradeService.CreatesellingTrade(request1);
                return true;
            } catch (InvalidTradeQuantityException e) {
                return false;
            }
        });

        Future<Boolean> future2 = executor.submit(() -> {
            ready.countDown();
            start.await();

            try {
                tradeService.CreatesellingTrade(request2);
                return true;
            } catch (InvalidTradeQuantityException e) {
                return false;
            }
        });

        boolean result1;
        boolean result2;

        try {
            assertTrue(ready.await(10, TimeUnit.SECONDS));

            start.countDown();

            result1 = future1.get(30, TimeUnit.SECONDS);
            result2 = future2.get(30, TimeUnit.SECONDS);

        } finally {
            start.countDown();
            executor.shutdownNow();
        }

        assertNotEquals(result1, result2,
                "Only one sell trade should succeed");

        Wallet walletAfterSell = walletRepo.findByUserUsername(user.getUsername());

        PortfolioItem itemAfterSell = portfolioItemRepo.findByPortfolioIdAndAssetName(
                        portfolio.getId(), asset.getName()).orElseThrow();

        assertEquals(0, new BigDecimal("1800")
                .compareTo(walletAfterSell.getBalance()));

        assertEquals(0, BigDecimal.ZERO
                .compareTo(walletAfterSell.getReservedBalance()));

        assertEquals(0, new BigDecimal("2")
                .compareTo(itemAfterSell.getQuantity()));

        assertEquals(0, BigDecimal.ZERO
                .compareTo(itemAfterSell.getReservedQuantity()));

        assertEquals(0, new BigDecimal("100")
                .compareTo(itemAfterSell.getAverage_buy_price()));

        assertEquals(1L,
                tradeRepo.countByUserId(user.getId()));

        assertEquals(1L,
                portfolioItemRepo.countByPortfolioIdAndAssetId(
                        portfolio.getId(),
                        asset.getId()
                ));
    }

    @Test
    void shouldMaintainDataConsistencyWhenBuyAndSellExecuteConcurrently()
            throws InterruptedException, ExecutionException, TimeoutException {

        User user = factory.createUser();

        Wallet wallet = factory.createWallet(
                user,
                new BigDecimal("1000"),
                BigDecimal.ZERO
        );

        Portfolio portfolio = factory.createPortfolio(user);

        Asset asset = factory.createAsset(
                "Bitcoin", "BTC", new BigDecimal("100")
        );

        PortfolioItem item = new PortfolioItem();
        item.setPortfolio(portfolio);
        item.setAsset(asset);
        item.setQuantity(new BigDecimal("10"));
        item.setReservedQuantity(BigDecimal.ZERO);
        item.setAverage_buy_price(new BigDecimal("100"));
        item.setUpdated_at(LocalDateTime.now());

        portfolioItemRepo.saveAndFlush(item);

// BUY
        BuyTradeRequest buyRequest = new BuyTradeRequest();
        buyRequest.setUsername(user.getUsername());
        buyRequest.setPortfolioId(portfolio.getId());
        buyRequest.setAssetName(asset.getName());
        buyRequest.setQuantity(new BigDecimal("3"));
        buyRequest.setFromOrder(false);

// SELL
        SellTradeRequest sellRequest = new SellTradeRequest();
        sellRequest.setUsername(user.getUsername());
        sellRequest.setPortfolioId(portfolio.getId());
        sellRequest.setAssetName(asset.getName());
        sellRequest.setQuantity(new BigDecimal("5"));
        sellRequest.setPrice_at_trade(new BigDecimal("100"));
        sellRequest.setFromOrder(false);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready=new CountDownLatch(2);
        CountDownLatch start=new CountDownLatch(1);



        Future<Void> buyFuture = executor.submit(() -> {
            ready.countDown();
            start.await();

            tradeService.CreateBuyingTrade(buyRequest);

            return null;
        });

        Future<Void> sellFuture = executor.submit(() -> {
            ready.countDown();
            start.await();

            tradeService.CreatesellingTrade(sellRequest);

            return null;
        });

        try {
            assertTrue(ready.await(10, TimeUnit.SECONDS));

            start.countDown();

           buyFuture.get(30, TimeUnit.SECONDS);
           sellFuture.get(30, TimeUnit.SECONDS);

        } finally {
            start.countDown();
            executor.shutdownNow();
        }

        Wallet walletAfter = walletRepo.findByUserUsername(user.getUsername());

        PortfolioItem itemAfter = portfolioItemRepo.findByPortfolioIdAndAssetName(
                portfolio.getId(), asset.getName()).orElseThrow();

     assertEquals(0,walletAfter.getBalance().compareTo(new BigDecimal("1200")));
        assertEquals(0,itemAfter.getQuantity().compareTo(new BigDecimal("8")));

        assertEquals(2L, tradeRepo.countByUserId(user.getId()));

        assertEquals(0, walletAfter.getReservedBalance()
                .compareTo(BigDecimal.ZERO));

        assertEquals(0, itemAfter.getReservedQuantity()
                .compareTo(BigDecimal.ZERO));

        assertEquals(0, itemAfter.getAverage_buy_price()
                .compareTo(new BigDecimal("100")));

        assertEquals(1L,
                portfolioItemRepo.countByPortfolioIdAndAssetId(
                        portfolio.getId(), asset.getId()));


    }

    @Test
    void shouldCreateOnlyOnePortfolioItemWhenFirstBuyTradesExecuteConcurrently()
            throws InterruptedException, ExecutionException, TimeoutException {

        User user = factory.createUser();

        Wallet wallet = factory.createWallet(
                user,
                new BigDecimal("1000"),
                BigDecimal.ZERO
        );

        Portfolio portfolio = factory.createPortfolio(user);

        Asset asset = factory.createAsset(
                "Bitcoin", "BTC", new BigDecimal("100")
        );

// First BUY
        BuyTradeRequest request1 = new BuyTradeRequest();
        request1.setUsername(user.getUsername());
        request1.setPortfolioId(portfolio.getId());
        request1.setAssetName(asset.getName());
        request1.setQuantity(new BigDecimal("2"));
        request1.setFromOrder(false);

// Second BUY
        BuyTradeRequest request2 = new BuyTradeRequest();
        request2.setUsername(user.getUsername());
        request2.setPortfolioId(portfolio.getId());
        request2.setAssetName(asset.getName());
        request2.setQuantity(new BigDecimal("3"));
        request2.setFromOrder(false);


        assertEquals(0L,
                portfolioItemRepo.countByPortfolioIdAndAssetId(
                        portfolio.getId(),
                        asset.getId()));


        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready=new CountDownLatch(2);
        CountDownLatch start=new CountDownLatch(1);

        Future<?> future1=executor.submit(()->{

            ready.countDown();
            start.await();

            tradeService.CreateBuyingTrade(request1);
            return null;

        });

        Future<?> future2=executor.submit(()->{

            ready.countDown();
            start.await();

            tradeService.CreateBuyingTrade(request2);
            return null;

        });

        try{
            assertTrue(ready.await(10,TimeUnit.SECONDS));
            start.countDown();

            future1.get(30, TimeUnit.SECONDS);
            future2.get(30, TimeUnit.SECONDS);

        }finally {
            start.countDown();
            executor.shutdownNow();
        }



        Wallet walletAfter = walletRepo.findByUserUsername(user.getUsername());

        assertEquals(0, new BigDecimal("500").compareTo(walletAfter.getBalance()));

        assertEquals(0, BigDecimal.ZERO.compareTo(walletAfter.getReservedBalance()));


        assertEquals(1L, portfolioItemRepo.countByPortfolioIdAndAssetId(
                       portfolio.getId(),
                        asset.getId()));


        PortfolioItem itemAfter = portfolioItemRepo.findByPortfolioIdAndAssetName(
                        portfolio.getId(),
                        asset.getName()).orElseThrow();

        assertEquals(0, new BigDecimal("5")
                .compareTo(itemAfter.getQuantity()));

        assertEquals(0, BigDecimal.ZERO
                .compareTo(itemAfter.getReservedQuantity()));

        assertEquals(0, new BigDecimal("100")
                .compareTo(itemAfter.getAverage_buy_price()));


        assertEquals(2L, tradeRepo.countByUserId(user.getId()));

    }

   @Test
   void shouldPreventOverspendingWhenBuyOrderAndMarketBuyExecuteConcurrently()
           throws InterruptedException, ExecutionException, TimeoutException
   {
       User user = factory.createUser();

       Wallet wallet = factory.createWallet(
               user,
               new BigDecimal("1000"),
               BigDecimal.ZERO
       );

       Portfolio portfolio = factory.createPortfolio(user);

       Asset asset = factory.createAsset(
               "Bitcoin",
               "BTC",
               new BigDecimal("100")
       );

       // Request 1: BUY Limit Order
       OrderRequest orderRequest = new OrderRequest();

       orderRequest.setUsername(user.getUsername());
       orderRequest.setPortfolioId(portfolio.getId());
       orderRequest.setAssetName(asset.getName());
       orderRequest.setType(TradeType.BUY);
       orderRequest.setOrderType(OrderType.LIMIT);
       orderRequest.setTargetPrice(new BigDecimal("80"));
       orderRequest.setQuantity(new BigDecimal("10"));

       // Request 2: Market BUY
       BuyTradeRequest tradeRequest = new BuyTradeRequest();

       tradeRequest.setUsername(user.getUsername());
       tradeRequest.setPortfolioId(portfolio.getId());
       tradeRequest.setAssetName(asset.getName());
       tradeRequest.setQuantity(new BigDecimal("8"));
       tradeRequest.setFromOrder(false);


       ExecutorService executor = Executors.newFixedThreadPool(2);

       CountDownLatch ready = new CountDownLatch(2);
       CountDownLatch start = new CountDownLatch(1);

       boolean orderResult;
       boolean tradeResult;

       try {

           Future<Boolean> orderFuture = executor.submit(() -> {
               ready.countDown();
               start.await();

               try {
                   orderService.createOrder(orderRequest);
                   return true;
               } catch (InsufficientFundsException e) {
                   return false;
               }
           });

           Future<Boolean> tradeFuture = executor.submit(() -> {
               ready.countDown();
               start.await();

               try {
                   tradeService.CreateBuyingTrade(tradeRequest);
                   return true;
               } catch (InsufficientFundsException e) {
                   return false;
               }
           });

           assertTrue(ready.await(10, TimeUnit.SECONDS));

           start.countDown();

           orderResult = orderFuture.get(30, TimeUnit.SECONDS);
           tradeResult = tradeFuture.get(30, TimeUnit.SECONDS);

       } finally {
           start.countDown();
           executor.shutdownNow();
       }


       assertNotEquals(orderResult, tradeResult, "Exactly one operation should succeed");

       Wallet walletAfter = walletRepo.findByUserUsername(user.getUsername());

       if (orderResult) {


           assertEquals(0, new BigDecimal("1000")
                   .compareTo(walletAfter.getBalance()));

           assertEquals(0, new BigDecimal("800")
                   .compareTo(walletAfter.getReservedBalance()));

           assertEquals(1L, orderRepo.countByUserId(user.getId()));
           assertEquals(0L, tradeRepo.countByUserId(user.getId()));

           assertEquals(0L, portfolioItemRepo.countByPortfolioIdAndAssetId(
                           portfolio.getId(), asset.getId()));

       } else {


           assertEquals(0, new BigDecimal("200")
                   .compareTo(walletAfter.getBalance()));

           assertEquals(0, BigDecimal.ZERO
                   .compareTo(walletAfter.getReservedBalance()));

           assertEquals(0L, orderRepo.countByUserId(user.getId()));

           assertEquals(1L, tradeRepo.countByUserId(user.getId()));

           assertEquals(1L, portfolioItemRepo.countByPortfolioIdAndAssetId(
                           portfolio.getId(), asset.getId()));

           PortfolioItem itemAfter = portfolioItemRepo.findByPortfolioIdAndAssetName(
                           portfolio.getId(), asset.getName()).orElseThrow();

           assertEquals(0, new BigDecimal("8")
                   .compareTo(itemAfter.getQuantity()));

           assertEquals(0, BigDecimal.ZERO
                   .compareTo(itemAfter.getReservedQuantity()));
       }


   }
    @Test
    void shouldPreventOversellingWhenSellOrderAndMarketSellExecuteConcurrently()
            throws InterruptedException, ExecutionException, TimeoutException {


        User user = factory.createUser();

        Wallet wallet = factory.createWallet(
                user,
                new BigDecimal("1000"),
                BigDecimal.ZERO
        );

        Portfolio portfolio = factory.createPortfolio(user);

        Asset asset = factory.createAsset(
                "Bitcoin",
                "BTC",
                new BigDecimal("100")
        );

        PortfolioItem item = new PortfolioItem();

        item.setPortfolio(portfolio);
        item.setAsset(asset);
        item.setQuantity(new BigDecimal("10"));
        item.setReservedQuantity(BigDecimal.ZERO);
        item.setAverage_buy_price(new BigDecimal("100"));
        item.setUpdated_at(LocalDateTime.now());

        portfolioItemRepo.saveAndFlush(item);

        // Request 1: SELL Limit Order
        OrderRequest orderRequest = new OrderRequest();

        orderRequest.setUsername(user.getUsername());
        orderRequest.setPortfolioId(portfolio.getId());
        orderRequest.setAssetName(asset.getName());
        orderRequest.setType(TradeType.SELL);
        orderRequest.setOrderType(OrderType.LIMIT);
        orderRequest.setTargetPrice(new BigDecimal("120"));
        orderRequest.setQuantity(new BigDecimal("8"));

        // Request 2: Market SELL
        SellTradeRequest tradeRequest = new SellTradeRequest();

        tradeRequest.setUsername(user.getUsername());
        tradeRequest.setPortfolioId(portfolio.getId());
        tradeRequest.setAssetName(asset.getName());
        tradeRequest.setQuantity(new BigDecimal("8"));
        tradeRequest.setPrice_at_trade(new BigDecimal("100"));
        tradeRequest.setFromOrder(false);


        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        boolean orderResult;
        boolean tradeResult;

        try {

            Future<Boolean> orderFuture = executor.submit(() -> {
                ready.countDown();
                start.await();

                try {
                    orderService.createOrder(orderRequest);
                    return true;
                } catch (InvalidTradeQuantityException e) {
                    return false;
                }
            });

            Future<Boolean> tradeFuture = executor.submit(() -> {
                ready.countDown();
                start.await();

                try {
                    tradeService.CreatesellingTrade(tradeRequest);
                    return true;
                } catch (InvalidTradeQuantityException e) {
                    return false;
                }
            });

            assertTrue(ready.await(10, TimeUnit.SECONDS));

            start.countDown();

            orderResult = orderFuture.get(30, TimeUnit.SECONDS);
            tradeResult = tradeFuture.get(30, TimeUnit.SECONDS);

        } finally {
            start.countDown();
            executor.shutdownNow();
        }


        assertNotEquals(orderResult, tradeResult, "Exactly one operation should succeed");

        PortfolioItem ItemAfter = portfolioItemRepo.
                findByPortfolioIdAndAssetName(portfolio.getId(), asset.getName()).orElseThrow();

      Wallet walletAfter=walletRepo.findByUserUsername(user.getUsername());


        if (orderResult) {


            assertEquals(0, new BigDecimal("10")
                    .compareTo(ItemAfter.getQuantity()));

            assertEquals(0, new BigDecimal("8")
                    .compareTo(ItemAfter.getReservedQuantity()));

            assertEquals(0, new BigDecimal("1000")
                    .compareTo(walletAfter.getBalance()));

            assertEquals(1L, orderRepo.countByUserId(user.getId()));
            assertEquals(0L, tradeRepo.countByUserId(user.getId()));


        } else {


            assertEquals(0, new BigDecimal("2")
                    .compareTo(ItemAfter.getQuantity()));

            assertEquals(0, BigDecimal.ZERO
                    .compareTo(ItemAfter.getReservedQuantity()));
            assertEquals(0, new BigDecimal("1800")
                    .compareTo(walletAfter.getBalance()));

            assertEquals(0L, orderRepo.countByUserId(user.getId()));

            assertEquals(1L, tradeRepo.countByUserId(user.getId()));


            PortfolioItem itemAfter = portfolioItemRepo.findByPortfolioIdAndAssetName(
                    portfolio.getId(), asset.getName()).orElseThrow();


            assertEquals(0, BigDecimal.ZERO
                    .compareTo(itemAfter.getReservedQuantity()));
        }








    }

    }





