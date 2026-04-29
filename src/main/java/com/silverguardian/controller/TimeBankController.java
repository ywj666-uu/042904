package com.silverguardian.controller;

import com.silverguardian.common.Result;
import com.silverguardian.common.UserContext;
import com.silverguardian.dto.TimeBankDTO;
import com.silverguardian.service.TimeBankService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Slf4j
@Api(tags = "时间银行API")
@RestController
@RequestMapping("/api/time-bank")
@RequiredArgsConstructor
public class TimeBankController {

    private final TimeBankService timeBankService;

    @ApiOperation("获取账户信息")
    @GetMapping("/account")
    public Result<TimeBankDTO.AccountSummaryDTO> getAccount() {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        TimeBankDTO.AccountSummaryDTO summary = timeBankService.getAccountSummary(userId);
        return Result.success(summary);
    }

    @ApiOperation("获取仪表盘数据")
    @GetMapping("/dashboard")
    public Result<TimeBankDTO.DashboardDTO> getDashboard() {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        TimeBankDTO.DashboardDTO dashboard = timeBankService.getDashboard(userId);
        return Result.success(dashboard);
    }

    @ApiOperation("创建服务记录")
    @PostMapping("/service")
    public Result<TimeBankDTO.ServiceRecordDTO> createService(
            @RequestBody TimeBankDTO.ServiceCreateDTO dto) {
        Long providerId = UserContext.getCurrentUserId();
        if (providerId == null) {
            return Result.error("请先登录");
        }

        TimeBankDTO.ServiceRecordDTO service = timeBankService.createService(dto, providerId);
        return Result.success(service);
    }

    @ApiOperation("接受服务")
    @PostMapping("/service/{serviceId}/accept")
    public Result<TimeBankDTO.ServiceRecordDTO> acceptService(
            @PathVariable Long serviceId) {
        Long receiverId = UserContext.getCurrentUserId();
        if (receiverId == null) {
            return Result.error("请先登录");
        }

        TimeBankDTO.ServiceRecordDTO service = timeBankService.acceptService(serviceId, receiverId);
        return Result.success(service);
    }

    @ApiOperation("开始服务")
    @PostMapping("/service/{serviceId}/start")
    public Result<TimeBankDTO.ServiceRecordDTO> startService(
            @PathVariable Long serviceId) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        TimeBankDTO.ServiceRecordDTO service = timeBankService.startService(serviceId, userId);
        return Result.success(service);
    }

    @ApiOperation("完成服务")
    @PostMapping("/service/complete")
    public Result<TimeBankDTO.ServiceRecordDTO> completeService(
            @RequestBody TimeBankDTO.ServiceCompleteDTO dto) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        TimeBankDTO.ServiceRecordDTO service = timeBankService.completeService(dto, userId);
        return Result.success(service);
    }

    @ApiOperation("验证服务并结算")
    @PostMapping("/service/verify")
    public Result<TimeBankDTO.ServiceRecordDTO> verifyService(
            @RequestBody TimeBankDTO.ServiceVerifyDTO dto) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        TimeBankDTO.ServiceRecordDTO service = timeBankService.verifyService(dto, userId);
        return Result.success(service);
    }

    @ApiOperation("取消服务")
    @PostMapping("/service/{serviceId}/cancel")
    public Result<TimeBankDTO.ServiceRecordDTO> cancelService(
            @PathVariable Long serviceId,
            @ApiParam("取消原因") @RequestParam(required = false) String reason) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        TimeBankDTO.ServiceRecordDTO service = timeBankService.cancelService(serviceId, userId, reason);
        return Result.success(service);
    }

    @ApiOperation("获取服务详情")
    @GetMapping("/service/{serviceId}")
    public Result<TimeBankDTO.ServiceRecordDTO> getService(@PathVariable Long serviceId) {
        TimeBankDTO.ServiceRecordDTO service = timeBankService.getServiceById(serviceId);
        return service != null ? Result.success(service) : Result.error("服务不存在");
    }

    @ApiOperation("获取用户的服务列表")
    @GetMapping("/services")
    public Result<List<TimeBankDTO.ServiceRecordDTO>> getServices(
            @ApiParam("角色：provider/receiver") @RequestParam(required = false) String role,
            @ApiParam("状态筛选") @RequestParam(required = false) String status) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        List<TimeBankDTO.ServiceRecordDTO> services = timeBankService.getServicesByUser(userId, status, role);
        return Result.success(services);
    }

    @ApiOperation("转账时长")
    @PostMapping("/transfer")
    public Result<TimeBankDTO.TransactionDTO> transferHours(
            @RequestBody TimeBankDTO.TransferDTO dto) {
        Long fromUserId = UserContext.getCurrentUserId();
        if (fromUserId == null) {
            return Result.error("请先登录");
        }

        try {
            TimeBankDTO.TransactionDTO transaction = timeBankService.transferHours(dto, fromUserId);
            return Result.success(transaction);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        }
    }

    @ApiOperation("捐赠时长")
    @PostMapping("/donate")
    public Result<TimeBankDTO.TransactionDTO> donateHours(
            @RequestBody TimeBankDTO.DonationDTO dto) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        try {
            TimeBankDTO.TransactionDTO transaction = timeBankService.donateHours(dto, userId);
            return Result.success(transaction);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        }
    }

    @ApiOperation("获取交易详情")
    @GetMapping("/transaction/{transactionId}")
    public Result<TimeBankDTO.TransactionDTO> getTransaction(@PathVariable Long transactionId) {
        TimeBankDTO.TransactionDTO transaction = timeBankService.getTransactionById(transactionId);
        return transaction != null ? Result.success(transaction) : Result.error("交易不存在");
    }

    @ApiOperation("获取交易记录")
    @GetMapping("/transactions")
    public Result<List<TimeBankDTO.TransactionDTO>> getTransactions(
            @ApiParam("交易类型筛选") @RequestParam(required = false) String type,
            @ApiParam("返回数量限制") @RequestParam(required = false) Integer limit) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        List<TimeBankDTO.TransactionDTO> transactions = timeBankService.getTransactionsByUser(userId, type, limit);
        return Result.success(transactions);
    }

    @ApiOperation("获取区块详情")
    @GetMapping("/block/{blockId}")
    public Result<TimeBankDTO.BlockDTO> getBlock(@PathVariable Long blockId) {
        TimeBankDTO.BlockDTO block = timeBankService.getBlockById(blockId);
        return block != null ? Result.success(block) : Result.error("区块不存在");
    }

    @ApiOperation("获取区块详情（按区块号）")
    @GetMapping("/block/number/{blockNumber}")
    public Result<TimeBankDTO.BlockDTO> getBlockByNumber(@PathVariable Long blockNumber) {
        TimeBankDTO.BlockDTO block = timeBankService.getBlockByNumber(blockNumber);
        return block != null ? Result.success(block) : Result.error("区块不存在");
    }

    @ApiOperation("获取最新区块列表")
    @GetMapping("/blocks/recent")
    public Result<List<TimeBankDTO.BlockSimpleDTO>> getRecentBlocks(
            @ApiParam("返回数量，默认10") @RequestParam(required = false) Integer limit) {
        List<TimeBankDTO.BlockSimpleDTO> blocks = timeBankService.getRecentBlocks(limit != null ? limit : 10);
        return Result.success(blocks);
    }

    @ApiOperation("获取最新区块号")
    @GetMapping("/block/latest-number")
    public Result<Long> getLatestBlockNumber() {
        Long blockNumber = timeBankService.getLatestBlockNumber();
        return Result.success(blockNumber);
    }

    @ApiOperation("获取区块链哈希")
    @GetMapping("/chain/hash")
    public Result<String> getChainHash() {
        String hash = timeBankService.getChainHash();
        return Result.success(hash);
    }

    @ApiOperation("验证交易")
    @GetMapping("/verify/transaction/{transactionHash}")
    public Result<Boolean> verifyTransaction(@PathVariable String transactionHash) {
        boolean verified = timeBankService.verifyTransaction(transactionHash);
        return Result.success(verified);
    }

    @ApiOperation("验证区块")
    @GetMapping("/verify/block/{blockNumber}")
    public Result<Boolean> verifyBlock(@PathVariable Long blockNumber) {
        boolean verified = timeBankService.verifyBlock(blockNumber);
        return Result.success(verified);
    }

    @ApiOperation("获取可兑换物品列表")
    @GetMapping("/exchange/items")
    public Result<List<TimeBankDTO.ExchangeItemDTO>> getExchangeItems(
            @ApiParam("分类筛选") @RequestParam(required = false) String category,
            @ApiParam("状态筛选") @RequestParam(required = false) String status) {
        List<TimeBankDTO.ExchangeItemDTO> items = timeBankService.getExchangeItems(category, status);
        return Result.success(items);
    }

    @ApiOperation("获取可兑换物品详情")
    @GetMapping("/exchange/item/{itemId}")
    public Result<TimeBankDTO.ExchangeItemDTO> getExchangeItem(@PathVariable Long itemId) {
        TimeBankDTO.ExchangeItemDTO item = timeBankService.getExchangeItemById(itemId);
        return item != null ? Result.success(item) : Result.error("物品不存在");
    }

    @ApiOperation("创建兑换请求")
    @PostMapping("/exchange/request")
    public Result<TimeBankDTO.ExchangeRequestDTO> createExchangeRequest(
            @RequestBody TimeBankDTO.ExchangeCreateDTO dto) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        try {
            TimeBankDTO.ExchangeRequestDTO request = timeBankService.createExchangeRequest(dto, userId);
            return Result.success(request);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        }
    }

    @ApiOperation("取消兑换请求")
    @PostMapping("/exchange/request/{requestId}/cancel")
    public Result<TimeBankDTO.ExchangeRequestDTO> cancelExchangeRequest(
            @PathVariable Long requestId) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        try {
            TimeBankDTO.ExchangeRequestDTO request = timeBankService.cancelExchangeRequest(requestId, userId);
            return Result.success(request);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        }
    }

    @ApiOperation("获取兑换请求详情")
    @GetMapping("/exchange/request/{requestId}")
    public Result<TimeBankDTO.ExchangeRequestDTO> getExchangeRequest(@PathVariable Long requestId) {
        TimeBankDTO.ExchangeRequestDTO request = timeBankService.getExchangeRequestById(requestId);
        return request != null ? Result.success(request) : Result.error("兑换请求不存在");
    }

    @ApiOperation("获取用户的兑换请求列表")
    @GetMapping("/exchange/requests")
    public Result<List<TimeBankDTO.ExchangeRequestDTO>> getExchangeRequests(
            @ApiParam("状态筛选") @RequestParam(required = false) String status) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        List<TimeBankDTO.ExchangeRequestDTO> requests = timeBankService.getExchangeRequestsByUser(userId, status);
        return Result.success(requests);
    }

    @ApiOperation("获取统计信息")
    @GetMapping("/statistics")
    public Result<TimeBankDTO.StatisticDTO> getStatistics() {
        TimeBankDTO.StatisticDTO stats = timeBankService.getStatistics();
        return Result.success(stats);
    }

    @ApiOperation("获取日期范围统计")
    @GetMapping("/statistics/date-range")
    public Result<Map<String, Object>> getStatisticsByDateRange(
            @ApiParam("开始日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @ApiParam("结束日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        Map<String, Object> stats = timeBankService.getStatisticsByDateRange(startDate, endDate);
        return Result.success(stats);
    }

    @ApiOperation("初始化服务类型（管理接口）")
    @PostMapping("/admin/init-service-types")
    public Result<String> initServiceTypes() {
        timeBankService.initServiceTypes();
        return Result.success("服务类型初始化完成");
    }

    @ApiOperation("初始化兑换物品（管理接口）")
    @PostMapping("/admin/init-exchange-items")
    public Result<String> initExchangeItems() {
        timeBankService.initExchangeItems();
        return Result.success("兑换物品初始化完成");
    }

    @ApiOperation("处理已完成的服务（定时任务接口）")
    @PostMapping("/admin/process-completed-services")
    public Result<String> processCompletedServices() {
        timeBankService.verifyCompletedServices();
        return Result.success("已处理完成的服务");
    }

    @ApiOperation("挖矿（定时任务接口）")
    @PostMapping("/admin/mine")
    public Result<TimeBankDTO.BlockDTO> mineBlock() {
        TimeBankDTO.BlockDTO block = timeBankService.mineBlock(0L);
        return block != null ? Result.success(block) : Result.error("没有待挖矿的交易");
    }
}
