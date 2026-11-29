package com.myProject.demo.integrationtest;

import com.myProject.demo.BaseIntegrationTest;
import com.myProject.demo.DTO.BuyTradeResponse;
import com.myProject.demo.DTO.OrderRequest;
import com.myProject.demo.Enums.AssetType;
import com.myProject.demo.Enums.OrderStatus;
import com.myProject.demo.Enums.OrderType;
import com.myProject.demo.Enums.TradeType;
import com.myProject.demo.Exceptions.InsufficientFundsException;
import com.myProject.demo.Exceptions.InvalidOrderStatusException;
import com.myProject.demo.Models.*;
import com.myProject.demo.Repositories.*;
import com.myProject.demo.Services.OrderExecutionService;
import com.myProject.demo.Services.OrderService;
import com.myProject.demo.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

public class OrderExecutionConcurrencyIT extends BaseIntegrationTest {

    @Autowired
    private OrderExecutionService orderExecutionService;
   @Autowired
     OrderRepo orderRepo;
   @Autowired
      TradeRepo tradeRepo;
   @Autowired
   WalletRepo walletRepo;
   @Autowired
    OrderService orderService;
   @Autowired
   OrderExecutionService orderExecution;
    @Autowired
    private JdbcTemplate jdbcTemplate;

   @Autowired
    TestDataFactory factory;



    @ParameterizedTest
    @ValueSource(ints={2,10,100})
    void shouldExecuteSameOrderOnlyOnce(int taskCount) throws InterruptedException, ExecutionException, TimeoutException {

        User user = factory.createUser();

        Wallet wallet = factory.createWallet(
                user,
                new BigDecimal("10000.00"),
                new BigDecimal("500.00")
        );

        Portfolio portfolio = factory.createPortfolio(user);

        String uniqueId = UUID.randomUUID()
                .toString().substring(0, 8);
        Asset asset = factory.createAsset(
                "Bitcoin_" + uniqueId,
                "BTC_" + uniqueId,
                new BigDecimal("50000.00")
        );

        Order order = factory.createBuyOrder(
                user,
                portfolio,
                asset,
                new BigDecimal("50000.00"),
                new BigDecimal("0.01")
        );

        Long orderId = order.getId();


        int threadCount = Math.min(taskCount, 10);

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);

        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < taskCount; i++) {
            futures.add(executor.submit(() -> {

                ready.countDown();

                start.await();

                orderExecutionService.executeOrder(orderId);

                return null;
            }));
        }

        try {
            assertTrue(ready.await(10, TimeUnit.SECONDS),
                    "Threads were not ready");

            start.countDown();

            for (Future<?> future : futures) {
                try {
                    future.get(30, TimeUnit.SECONDS);
                } catch (ExecutionException e) {
                    e.getCause().printStackTrace();
                    throw e;
                }
            }
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
        Order savedOrder = orderRepo.findById(orderId)
                .orElseThrow();

        assertEquals(OrderStatus.EXECUTED, savedOrder.getStatus());

        List<BuyTradeResponse> buyTrades =
                tradeRepo.findBuytradesByPortfolioId(
                        portfolio.getId(),
                        TradeType.BUY
                );

        assertEquals(
                1,
                buyTrades.size(),
                "The order must create exactly one BUY trade"
        );



    }
    @Test
    void shouldCreateOnlyOneOrderWhenBalanceIsInsufficientForBoth() throws InterruptedException,ExecutionException, TimeoutException
    {
        User user = factory.createUser();

        Wallet wallet = factory.createWallet(
                user,
                new BigDecimal("1000.00"),
                BigDecimal.ZERO
        );

        Portfolio portfolio = factory.createPortfolio(user);

        Asset asset1 = factory.createAsset(
                "Bitcoin",
                "BTC",
                new BigDecimal("400.00")
        );
        Asset asset2 = factory.createAsset(
                "Ethereum",
                "ETH",
                new BigDecimal("200.00")
        );


        BigDecimal targetPrice1 = new BigDecimal("400");
        BigDecimal quantity1 = new BigDecimal("2");
        OrderRequest request1 = new OrderRequest();

        request1.setUsername(user.getUsername());
        request1.setPortfolioId(portfolio.getId());
        request1.setAssetName(asset1.getName());
        request1.setType(TradeType.BUY);
        request1.setOrderType(OrderType.LIMIT);
        request1.setTargetPrice(targetPrice1);
        request1.setQuantity(quantity1);

        BigDecimal targetPrice2 = new BigDecimal("200");
        BigDecimal quantity2 = new BigDecimal("4");

        OrderRequest request2 = new OrderRequest();
        request2.setUsername(user.getUsername());
        request2.setPortfolioId(portfolio.getId());
        request2.setAssetName(asset2.getName());
        request2.setType(TradeType.BUY);
        request2.setOrderType(OrderType.LIMIT);
        request2.setTargetPrice(targetPrice2);
        request2.setQuantity(quantity2);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);


        Future<Boolean> future1=executor.submit(()->{
            ready.countDown();
            start.await();
            try {
                orderService.createOrder(request1);
                return true;

            } catch (InsufficientFundsException e) {
                return false;
            }

        });

        Future<Boolean> future2=executor.submit(()->{
            ready.countDown();
            start.await();
            try {
                orderService.createOrder(request2);
                return true;

            } catch (InsufficientFundsException e) {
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
        Wallet updatedWallet =
                walletRepo.findByUserUsername(user.getUsername());

        assertNotEquals(result1, result2);



        assertEquals(
                0,
                new BigDecimal("800").compareTo(updatedWallet.getReservedBalance())
        );
        assertEquals(
                0,
                new BigDecimal("800").compareTo(updatedWallet.getReservedBalance())
        );





    }

    @Test
    void shouldEitherExecuteOrCancelOrderWhenBothAreRequestedConcurrently() throws InterruptedException,ExecutionException, TimeoutException {
        User user = factory.createUser();

        factory.createWallet(
                user,
                new BigDecimal("1000.00"),
                new BigDecimal("800.00")
        );

        Portfolio portfolio = factory.createPortfolio(user);

        Asset asset = factory.createAsset(
                "Bitcoin",
                "BTC",
                new BigDecimal("400.00")
        );

        Order order = factory.createBuyOrder(
                user,
                portfolio,
                asset,
                new BigDecimal("400.00"),
                new BigDecimal("2")
        );
        Long orderId = order.getId();

        //act
        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Future<Void> future1= executor.submit(()->
        {
            ready.countDown();
            start.await();

            orderExecution.executeOrder(orderId);
            return null;


        });

        Future<Void> future2= executor.submit(()->
        {
            ready.countDown();
            start.await();

            try {
                orderService.cancelOrder(orderId);
            } catch (InvalidOrderStatusException e) {
              e.getMessage();
            }

            return null;
        });
        try {
            assertTrue(ready.await(10, TimeUnit.SECONDS));

            start.countDown();

            future1.get(30, TimeUnit.SECONDS);
            future2.get(30, TimeUnit.SECONDS);

        } finally {
            start.countDown();
            executor.shutdownNow();
        }

        Order updatedOrder = orderRepo.findById(orderId)
                .orElseThrow();

        Wallet updatedWallet =
                walletRepo.findByUserUsername(user.getUsername());

        OrderStatus status = updatedOrder.getStatus();

        assertTrue(
                status == OrderStatus.EXECUTED ||
                        status == OrderStatus.CANCELLED
        );

        long tradeCount = tradeRepo.countByUserId(user.getId());
        if (status == OrderStatus.EXECUTED) {

            assertEquals(1L, tradeCount);

            assertEquals(
                    0,
                    updatedWallet.getBalance()
                            .compareTo(new BigDecimal("200.00"))
            );

        }else if (status == OrderStatus.CANCELLED) {

            assertEquals(0L, tradeCount);

            assertEquals(
                    0,
                    updatedWallet.getBalance()
                            .compareTo(new BigDecimal("1000.00"))
            );
        }



    }


    @Test
    void shouldRollbackAllChangesWhenOrderExecutionFails() {
        User user = factory.createUser();

        Wallet wallet = factory.createWallet(
                user,
                new BigDecimal("1000.00"),
                new BigDecimal("800.00")
        );

        Portfolio portfolio = factory.createPortfolio(user);

        Asset asset = factory.createAsset(
                "Bitcoin",
                "BTC",
                new BigDecimal("400.00")
        );

        Order order = factory.createBuyOrder(
                user,
                portfolio,
                asset,
                new BigDecimal("400.00"),
                new BigDecimal("2")
        );

        Long orderId = order.getId();
        jdbcTemplate.execute(
                "ALTER TABLE ledger_entries " +
                        "ADD CONSTRAINT test_reject_ledger " +
                        "CHECK (wallet_id <> " + wallet.getId() + ")"
        );
        try {

            assertThrows(
                    DataIntegrityViolationException.class,
                    () -> orderExecution.executeOrder(orderId)
            );

        } finally {

            jdbcTemplate.execute(
                    "ALTER TABLE ledger_entries " +
                            "DROP CONSTRAINT IF EXISTS test_reject_ledger"
            );
        }


    }




}
