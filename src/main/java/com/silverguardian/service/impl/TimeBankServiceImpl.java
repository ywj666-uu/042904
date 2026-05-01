package com.silverguardian.service.impl;

import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.silverguardian.dto.TimeBankDTO;
import com.silverguardian.entity.*;
import com.silverguardian.mapper.*;
import com.silverguardian.service.TimeBankService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class TimeBankServiceImpl implements TimeBankService {

    private final TimeBankAccountMapper timeBankAccountMapper;
    private final ServiceRecordMapper serviceRecordMapper;
    private final TimeBankTransactionMapper timeBankTransactionMapper;
    private final BlockMapper blockMapper;
    private final ServiceTypeMapper serviceTypeMapper;
    private final ExchangeItemMapper exchangeItemMapper;
    private final ExchangeRequestMapper exchangeRequestMapper;
    private final UserMapper userMapper;

    private final Queue<TimeBankTransaction> pendingTransactions = new ConcurrentLinkedQueue<>();

    private static final String HASH_ALGORITHM = "SHA-256";
    private static final long DIFFICULTY = 4;
    private static final String PREFIX = "0";

    private static final Map<String, String> STATUS_NAMES = new LinkedHashMap<>();
    static {
        STATUS_NAMES.put("pending", "待确认");
        STATUS_NAMES.put("scheduled", "已预约");
        STATUS_NAMES.put("in_progress", "进行中");
        STATUS_NAMES.put("completed", "已完成");
        STATUS_NAMES.put("verified", "已验证");
        STATUS_NAMES.put("paid", "已结算");
        STATUS_NAMES.put("cancelled", "已取消");
        STATUS_NAMES.put("rejected", "已拒绝");
        STATUS_NAMES.put("disputed", "有争议");
    }

    @Override
    @Transactional
    public TimeBankAccount createAccount(Long userId) {
        Optional<TimeBankAccount> existing = timeBankAccountMapper.findByUserId(userId);
        if (existing.isPresent()) {
            return existing.get();
        }

        TimeBankAccount account = new TimeBankAccount();
        account.setUserId(userId);
        account.setAccountAddress(generateAddress(userId));
        account.setBalanceHours(BigDecimal.ZERO);
        account.setTotalEarnedHours(BigDecimal.ZERO);
        account.setTotalSpentHours(BigDecimal.ZERO);
        account.setTotalDonatedHours(BigDecimal.ZERO);
        account.setTotalTransactions(0);
        account.setTotalServicesProvided(0);
        account.setTotalServicesReceived(0);
        account.setTrustScore(50);
        account.setAccountStatus(TimeBankAccount.AccountStatus.ACTIVE.getCode());

        timeBankAccountMapper.insert(account);

        log.info("已创建时间银行账户: userId={}, address={}", userId, account.getAccountAddress());
        return account;
    }

    @Override
    public TimeBankAccount getAccount(Long userId) {
        return timeBankAccountMapper.findByUserId(userId).orElseGet(() -> createAccount(userId));
    }

    @Override
    public TimeBankDTO.AccountSummaryDTO getAccountSummary(Long userId) {
        TimeBankAccount account = getAccount(userId);

        TimeBankDTO.AccountSummaryDTO summary = new TimeBankDTO.AccountSummaryDTO();
        summary.setAccountId(account.getId());
        summary.setUserId(account.getUserId());
        summary.setAccountAddress(account.getAccountAddress());
        summary.setBalanceHours(account.getBalanceHours());
        summary.setTotalEarnedHours(account.getTotalEarnedHours());
        summary.setTotalSpentHours(account.getTotalSpentHours());
        summary.setTotalDonatedHours(account.getTotalDonatedHours());
        summary.setTotalTransactions(account.getTotalTransactions());
        summary.setTotalServicesProvided(account.getTotalServicesProvided());
        summary.setTotalServicesReceived(account.getTotalServicesReceived());
        summary.setTrustScore(account.getTrustScore());
        summary.setAccountStatus(account.getAccountStatus());
        summary.setLastTransactionAt(account.getLastTransactionAt());

        Double avgProviderRating = serviceRecordMapper.getAverageProviderRating(userId);
        Double avgReceiverRating = serviceRecordMapper.getAverageReceiverRating(userId);
        summary.setAverageProviderRating(avgProviderRating != null ? round(avgProviderRating, 2) : null);
        summary.setAverageReceiverRating(avgReceiverRating != null ? round(avgReceiverRating, 2) : null);

        return summary;
    }

    @Override
    public BigDecimal getBalance(Long userId) {
        return timeBankAccountMapper.getBalanceByUserId(userId);
    }

    @Override
    public TimeBankDTO.DashboardDTO getDashboard(Long userId) {
        TimeBankDTO.DashboardDTO dashboard = new TimeBankDTO.DashboardDTO();

        dashboard.setAccount(getAccountSummary(userId));

        dashboard.setPendingServicesAsProvider(
                serviceRecordMapper.findByProviderAndStatus(userId, ServiceRecord.ServiceStatus.PENDING.getCode()).size()
        );
        dashboard.setPendingServicesAsReceiver(
                serviceRecordMapper.findByReceiverAndStatus(userId, ServiceRecord.ServiceStatus.PENDING.getCode()).size()
        );

        LocalDate now = LocalDate.now();
        LocalDate monthStart = now.withDayOfMonth(1);

        List<ServiceRecord> thisMonthServices = serviceRecordMapper.selectList(
                new LambdaQueryWrapper<ServiceRecord>()
                        .eq(ServiceRecord::getProviderId, userId)
                        .ge(ServiceRecord::getCreatedAt, monthStart.atStartOfDay())
                        .eq(ServiceRecord::getIsDeleted, false)
        );

        dashboard.setCompletedServicesThisMonth(
                (int) thisMonthServices.stream()
                        .filter(s -> ServiceRecord.ServiceStatus.VERIFIED.getCode().equals(s.getStatus()))
                        .count()
        );

        dashboard.setRecentServices(getRecentServices(userId, 5));
        dashboard.setRecentTransactions(getRecentTransactions(userId, 5));

        return dashboard;
    }

    @Override
    @Transactional
    public TimeBankDTO.ServiceRecordDTO createService(TimeBankDTO.ServiceCreateDTO dto, Long providerId) {
        TimeBankAccount providerAccount = getAccount(providerId);

        ServiceRecord record = new ServiceRecord();
        record.setServiceCode(generateServiceCode());
        record.setProviderId(providerId);
        record.setReceiverId(dto.getReceiverId());
        record.setServiceType(dto.getServiceType());

        ServiceType serviceType = serviceTypeMapper.selectOne(
                new LambdaQueryWrapper<ServiceType>()
                        .eq(ServiceType::getTypeCode, dto.getServiceType())
                        .eq(ServiceType::getIsActive, true)
                        .eq(ServiceType::getIsDeleted, false)
                        .last("LIMIT 1")
        );

        if (serviceType != null) {
            record.setServiceTypeName(serviceType.getTypeName());
        }

        record.setTitle(dto.getTitle());
        record.setDescription(dto.getDescription());
        record.setScheduledAt(dto.getScheduledAt());
        record.setAgreedHours(dto.getAgreedHours());
        record.setLocation(dto.getLocation());
        record.setAddress(dto.getAddress());
        record.setStatus(ServiceRecord.ServiceStatus.PENDING.getCode());

        serviceRecordMapper.insert(record);

        log.info("已创建服务记录: serviceCode={}, providerId={}", record.getServiceCode(), providerId);
        return convertToServiceDTO(record);
    }

    @Override
    @Transactional
    public TimeBankDTO.ServiceRecordDTO acceptService(Long serviceId, Long receiverId) {
        ServiceRecord record = serviceRecordMapper.selectById(serviceId);
        if (record == null) {
            throw new RuntimeException("服务记录不存在");
        }

        if (!ServiceRecord.ServiceStatus.PENDING.getCode().equals(record.getStatus())) {
            throw new RuntimeException("服务状态不允许接受");
        }

        if (receiverId != null) {
            record.setReceiverId(receiverId);
        }

        record.setStatus(ServiceRecord.ServiceStatus.SCHEDULED.getCode());
        serviceRecordMapper.updateById(record);

        log.info("服务已被接受: serviceId={}, receiverId={}", serviceId, receiverId);
        return convertToServiceDTO(record);
    }

    @Override
    @Transactional
    public TimeBankDTO.ServiceRecordDTO startService(Long serviceId, Long userId) {
        ServiceRecord record = serviceRecordMapper.selectById(serviceId);
        if (record == null) {
            throw new RuntimeException("服务记录不存在");
        }

        if (!ServiceRecord.ServiceStatus.SCHEDULED.getCode().equals(record.getStatus())) {
            throw new RuntimeException("服务状态不允许开始");
        }

        record.setStatus(ServiceRecord.ServiceStatus.IN_PROGRESS.getCode());
        record.setStartedAt(LocalDateTime.now());
        serviceRecordMapper.updateById(record);

        log.info("服务已开始: serviceId={}", serviceId);
        return convertToServiceDTO(record);
    }

    @Override
    @Transactional
    public TimeBankDTO.ServiceRecordDTO completeService(TimeBankDTO.ServiceCompleteDTO dto, Long userId) {
        ServiceRecord record = serviceRecordMapper.selectById(dto.getServiceId());
        if (record == null) {
            throw new RuntimeException("服务记录不存在");
        }

        if (!ServiceRecord.ServiceStatus.IN_PROGRESS.getCode().equals(record.getStatus())) {
            throw new RuntimeException("服务状态不允许完成");
        }

        record.setStatus(ServiceRecord.ServiceStatus.COMPLETED.getCode());
        record.setCompletedAt(LocalDateTime.now());
        record.setActualHours(dto.getActualHours() != null ? dto.getActualHours() : record.getAgreedHours());
        record.setProviderNotes(dto.getProviderNotes());
        record.setReceiverRating(dto.getReceiverRating());
        record.setReceiverFeedback(dto.getReceiverFeedback());

        serviceRecordMapper.updateById(record);

        log.info("服务已完成: serviceId={}, actualHours={}", dto.getServiceId(), record.getActualHours());
        return convertToServiceDTO(record);
    }

    @Override
    @Transactional
    public TimeBankDTO.ServiceRecordDTO verifyService(TimeBankDTO.ServiceVerifyDTO dto, Long userId) {
        ServiceRecord record = serviceRecordMapper.selectById(dto.getServiceId());
        if (record == null) {
            throw new RuntimeException("服务记录不存在");
        }

        if (!ServiceRecord.ServiceStatus.COMPLETED.getCode().equals(record.getStatus())) {
            throw new RuntimeException("服务状态不允许验证");
        }

        record.setStatus(ServiceRecord.ServiceStatus.VERIFIED.getCode());
        record.setProviderRating(dto.getProviderRating());
        record.setProviderFeedback(dto.getProviderFeedback());
        record.setVerifiedAt(LocalDateTime.now());
        record.setVerifiedBy(userId);

        serviceRecordMapper.updateById(record);

        BigDecimal hours = record.getActualHours() != null ? record.getActualHours() : record.getAgreedHours();
        if (hours == null) {
            hours = BigDecimal.ONE;
        }

        if (record.getProviderId() != null) {
            TimeBankAccount providerAccount = getAccount(record.getProviderId());
            timeBankAccountMapper.addHours(providerAccount.getId(), hours);
            timeBankAccountMapper.incrementServicesProvided(providerAccount.getId());

            createTransaction(
                    null, record.getProviderId(), hours,
                    TimeBankTransaction.TransactionType.SERVICE_PAYMENT.getCode(),
                    "服务结算", "service", record.getId()
            );
        }

        if (record.getReceiverId() != null) {
            TimeBankAccount receiverAccount = getAccount(record.getReceiverId());
            timeBankAccountMapper.incrementServicesReceived(receiverAccount.getId());
        }

        log.info("服务已验证并结算: serviceId={}, hours={}", dto.getServiceId(), hours);
        return convertToServiceDTO(record);
    }

    @Override
    @Transactional
    public TimeBankDTO.ServiceRecordDTO cancelService(Long serviceId, Long userId, String reason) {
        ServiceRecord record = serviceRecordMapper.selectById(serviceId);
        if (record == null) {
            throw new RuntimeException("服务记录不存在");
        }

        record.setStatus(ServiceRecord.ServiceStatus.CANCELLED.getCode());
        record.setCancellationReason(reason);
        record.setCancelledBy(userId);
        record.setCancelledAt(LocalDateTime.now());

        serviceRecordMapper.updateById(record);

        log.info("服务已取消: serviceId={}, userId={}", serviceId, userId);
        return convertToServiceDTO(record);
    }

    @Override
    public TimeBankDTO.ServiceRecordDTO rejectService(Long serviceId, Long userId, String reason) {
        ServiceRecord record = serviceRecordMapper.selectById(serviceId);
        if (record == null) {
            throw new RuntimeException("服务记录不存在");
        }

        record.setStatus(ServiceRecord.ServiceStatus.REJECTED.getCode());
        record.setRejectReason(reason);

        serviceRecordMapper.updateById(record);

        log.info("服务已拒绝: serviceId={}, userId={}", serviceId, userId);
        return convertToServiceDTO(record);
    }

    @Override
    public TimeBankDTO.ServiceRecordDTO getServiceById(Long serviceId) {
        ServiceRecord record = serviceRecordMapper.selectById(serviceId);
        return record != null ? convertToServiceDTO(record) : null;
    }

    @Override
    public List<TimeBankDTO.ServiceRecordDTO> getServicesByUser(Long userId, String status, String role) {
        List<ServiceRecord> records;

        if ("provider".equals(role)) {
            records = status != null
                    ? serviceRecordMapper.findByProviderAndStatus(userId, status)
                    : serviceRecordMapper.findByProviderId(userId);
        } else if ("receiver".equals(role)) {
            records = status != null
                    ? serviceRecordMapper.findByReceiverAndStatus(userId, status)
                    : serviceRecordMapper.findByReceiverId(userId);
        } else {
            records = serviceRecordMapper.findByUserId(userId);
        }

        return records.stream().map(this::convertToServiceDTO).collect(Collectors.toList());
    }

    @Override
    public List<TimeBankDTO.ServiceRecordDTO> getServicesAsProvider(Long userId, String status) {
        return getServicesByUser(userId, status, "provider");
    }

    @Override
    public List<TimeBankDTO.ServiceRecordDTO> getServicesAsReceiver(Long userId, String status) {
        return getServicesByUser(userId, status, "receiver");
    }

    @Override
    @Transactional
    public TimeBankDTO.TransactionDTO transferHours(TimeBankDTO.TransferDTO dto, Long fromUserId) {
        TimeBankAccount fromAccount = getAccount(fromUserId);

        Long toUserId;
        if (dto.getToUserId() != null) {
            toUserId = dto.getToUserId();
        } else if (StringUtils.hasText(dto.getToUserPhone())) {
            User user = userMapper.selectOne(
                    new LambdaQueryWrapper<User>()
                            .eq(User::getPhone, dto.getToUserPhone())
                            .eq(User::getIsDeleted, false)
                            .last("LIMIT 1")
            );
            if (user == null) {
                throw new RuntimeException("接收方不存在");
            }
            toUserId = user.getId();
        } else {
            throw new RuntimeException("请指定接收方");
        }

        if (fromUserId.equals(toUserId)) {
            throw new RuntimeException("不能转账给自己");
        }

        TimeBankAccount toAccount = getAccount(toUserId);

        if (fromAccount.getBalanceHours().compareTo(dto.getAmountHours()) < 0) {
            throw new RuntimeException("余额不足");
        }

        int fromResult = timeBankAccountMapper.subtractHours(fromAccount.getId(), dto.getAmountHours());
        if (fromResult == 0) {
            throw new RuntimeException("余额不足");
        }

        timeBankAccountMapper.addHours(toAccount.getId(), dto.getAmountHours());

        TimeBankTransaction transaction = createTransaction(
                fromUserId, toUserId, dto.getAmountHours(),
                TimeBankTransaction.TransactionType.TRANSFER.getCode(),
                dto.getMemo() != null ? dto.getMemo() : "转账",
                "transfer", null
        );

        log.info("转账完成: from={}, to={}, amount={}", fromUserId, toUserId, dto.getAmountHours());
        return convertToTransactionDTO(transaction);
    }

    @Override
    @Transactional
    public TimeBankDTO.TransactionDTO donateHours(TimeBankDTO.DonationDTO dto, Long userId) {
        TimeBankAccount account = getAccount(userId);

        if (account.getBalanceHours().compareTo(dto.getAmountHours()) < 0) {
            throw new RuntimeException("余额不足");
        }

        int result = timeBankAccountMapper.subtractHours(account.getId(), dto.getAmountHours());
        if (result == 0) {
            throw new RuntimeException("余额不足");
        }

        timeBankAccountMapper.addDonationHours(account.getId(), dto.getAmountHours());

        TimeBankTransaction transaction = createTransaction(
                userId, null, dto.getAmountHours(),
                TimeBankTransaction.TransactionType.DONATION.getCode(),
                dto.getNote() != null ? dto.getNote() : "捐赠",
                "donation", null
        );

        log.info("捐赠完成: userId={}, amount={}", userId, dto.getAmountHours());
        return convertToTransactionDTO(transaction);
    }

    @Override
    public TimeBankDTO.TransactionDTO getTransactionById(Long transactionId) {
        TimeBankTransaction transaction = timeBankTransactionMapper.selectById(transactionId);
        return transaction != null ? convertToTransactionDTO(transaction) : null;
    }

    @Override
    public List<TimeBankDTO.TransactionDTO> getTransactionsByUser(Long userId, String type, Integer limit) {
        List<TimeBankTransaction> transactions = timeBankTransactionMapper.findByUserId(userId);

        if (StringUtils.hasText(type)) {
            transactions = transactions.stream()
                    .filter(t -> type.equals(t.getTransactionType()))
                    .collect(Collectors.toList());
        }

        return transactions.stream()
                .limit(limit != null ? limit : 20)
                .map(this::convertToTransactionDTO)
                .collect(Collectors.toList());
    }

    @Override
    public String generateTransactionHash(Long fromUserId, Long toUserId, BigDecimal amount, String type) {
        String data = String.format("%d_%d_%s_%s_%d",
                fromUserId != null ? fromUserId : 0,
                toUserId != null ? toUserId : 0,
                amount.toString(),
                type,
                System.currentTimeMillis()
        );
        return hash(data);
    }

    @Override
    public TimeBankDTO.BlockDTO getBlockById(Long blockId) {
        Block block = blockMapper.selectById(blockId);
        return block != null ? convertToBlockDTO(block) : null;
    }

    @Override
    public TimeBankDTO.BlockDTO getBlockByNumber(Long blockNumber) {
        Block block = blockMapper.findByBlockNumber(blockNumber).orElse(null);
        return block != null ? convertToBlockDTO(block) : null;
    }

    @Override
    public List<TimeBankDTO.BlockSimpleDTO> getRecentBlocks(Integer limit) {
        List<Block> blocks = blockMapper.findRecentBlocks(limit != null ? limit : 10);
        return blocks.stream().map(this::convertToBlockSimpleDTO).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public TimeBankDTO.BlockDTO mineBlock(Long minerId) {
        Long latestBlockNumber = getLatestBlockNumber();
        Block latestBlock = blockMapper.findByBlockNumber(latestBlockNumber).orElse(null);

        String previousHash = latestBlock != null ? latestBlock.getHash() : "0";

        List<TimeBankTransaction> transactionsToMine = new ArrayList<>();
        while (!pendingTransactions.isEmpty() && transactionsToMine.size() < 10) {
            transactionsToMine.add(pendingTransactions.poll());
        }

        if (transactionsToMine.isEmpty()) {
            return null;
        }

        String merkleRoot = calculateMerkleRoot(transactionsToMine);

        Block newBlock = new Block();
        newBlock.setBlockNumber(latestBlockNumber + 1);
        newBlock.setPreviousHash(previousHash);
        newBlock.setMerkleRoot(merkleRoot);
        newBlock.setTransactionCount(transactionsToMine.size());
        newBlock.setTransactions(JSON.toJSONString(transactionsToMine));
        newBlock.setTimestamp(LocalDateTime.now());
        newBlock.setStatus(Block.BlockStatus.MINING.getCode());
        newBlock.setDifficulty(DIFFICULTY);
        newBlock.setVersion(1);

        int nonce = proofOfWork(newBlock);
        newBlock.setNonce(nonce);
        newBlock.setHash(calculateBlockHash(newBlock));

        newBlock.setMinerId(minerId);
        newBlock.setMiningReward(BigDecimal.valueOf(0.1));
        newBlock.setStatus(Block.BlockStatus.MINED.getCode());

        blockMapper.insert(newBlock);

        for (TimeBankTransaction tx : transactionsToMine) {
            tx.setBlockId(newBlock.getId());
            tx.setStatus(TimeBankTransaction.TransactionStatus.IN_BLOCK.getCode());
            timeBankTransactionMapper.updateById(tx);
        }

        log.info("区块已挖出: blockNumber={}, txCount={}", newBlock.getBlockNumber(), transactionsToMine.size());
        return convertToBlockDTO(newBlock);
    }

    @Override
    public Long getLatestBlockNumber() {
        return blockMapper.getLatestBlockNumber().orElse(0L);
    }

    @Override
    public boolean verifyTransaction(String transactionHash) {
        TimeBankTransaction transaction = timeBankTransactionMapper.findByHash(transactionHash).orElse(null);
        return transaction != null && transaction.getBlockId() != null;
    }

    @Override
    public boolean verifyBlock(Long blockNumber) {
        Block block = blockMapper.findByBlockNumber(blockNumber).orElse(null);
        if (block == null) {
            return false;
        }

        String calculatedHash = calculateBlockHash(block);
        return block.getHash().equals(calculatedHash);
    }

    @Override
    public String getChainHash() {
        Long latestBlockNumber = getLatestBlockNumber();
        Block latestBlock = blockMapper.findByBlockNumber(latestBlockNumber).orElse(null);
        return latestBlock != null ? latestBlock.getHash() : null;
    }

    @Override
    @Transactional
    public void verifyCompletedServices() {
        List<ServiceRecord> completed = serviceRecordMapper.findCompletedPendingVerification();

        for (ServiceRecord record : completed) {
            LocalDateTime completedAt = record.getCompletedAt();
            if (completedAt == null) {
                continue;
            }

            long hoursSinceCompletion = ChronoUnit.HOURS.between(completedAt, LocalDateTime.now());

            if (hoursSinceCompletion >= 24) {
                record.setStatus(ServiceRecord.ServiceStatus.VERIFIED.getCode());
                record.setVerifiedAt(LocalDateTime.now());
                record.setVerifiedBy(0L);

                serviceRecordMapper.updateById(record);

                BigDecimal hours = record.getActualHours() != null ? record.getActualHours() : record.getAgreedHours();
                if (hours == null) {
                    hours = BigDecimal.ONE;
                }

                if (record.getProviderId() != null) {
                    TimeBankAccount providerAccount = getAccount(record.getProviderId());
                    timeBankAccountMapper.addHours(providerAccount.getId(), hours);
                    timeBankAccountMapper.incrementServicesProvided(providerAccount.getId());

                    createTransaction(
                            null, record.getProviderId(), hours,
                            TimeBankTransaction.TransactionType.SERVICE_PAYMENT.getCode(),
                            "自动结算服务", "service", record.getId()
                    );
                }

                log.info("自动验证完成服务: serviceId={}", record.getId());
            }
        }
    }

    @Override
    public void minePendingTransactions() {
        if (!pendingTransactions.isEmpty()) {
            mineBlock(0L);
        }
    }

    @Override
    @Transactional
    public TimeBankDTO.ExchangeRequestDTO createExchangeRequest(TimeBankDTO.ExchangeCreateDTO dto, Long userId) {
        TimeBankAccount account = getAccount(userId);
        ExchangeItem item = exchangeItemMapper.selectById(dto.getItemId());

        if (item == null) {
            throw new RuntimeException("兑换物品不存在");
        }

        if (!"active".equals(item.getStatus())) {
            throw new RuntimeException("物品不可兑换");
        }

        if (item.getStock() != null && item.getStock() <= 0) {
            throw new RuntimeException("库存不足");
        }

        int quantity = dto.getQuantity() != null ? dto.getQuantity() : 1;
        BigDecimal totalCost = item.getCostHours().multiply(BigDecimal.valueOf(quantity));

        if (account.getBalanceHours().compareTo(totalCost) < 0) {
            throw new RuntimeException("余额不足");
        }

        int result = timeBankAccountMapper.subtractHours(account.getId(), totalCost);
        if (result == 0) {
            throw new RuntimeException("余额不足");
        }

        ExchangeRequest request = new ExchangeRequest();
        request.setRequestCode(generateExchangeCode());
        request.setUserId(userId);
        request.setItemId(dto.getItemId());
        request.setItemCode(item.getItemCode());
        request.setItemName(item.getItemName());
        request.setQuantity(quantity);
        request.setCostHours(item.getCostHours());
        request.setTotalCostHours(totalCost);
        request.setStatus(ExchangeRequest.ExchangeStatus.PENDING.getCode());
        request.setRecipientName(dto.getRecipientName());
        request.setRecipientPhone(dto.getRecipientPhone());
        request.setDeliveryAddress(dto.getDeliveryAddress());

        exchangeRequestMapper.insert(request);

        createTransaction(
                userId, null, totalCost,
                TimeBankTransaction.TransactionType.EXCHANGE.getCode(),
                "兑换: " + item.getItemName(),
                "exchange", request.getId()
        );

        if (item.getStock() != null) {
            item.setStock(item.getStock() - quantity);
            exchangeItemMapper.updateById(item);
        }

        log.info("创建兑换请求: requestCode={}, userId={}, item={}", request.getRequestCode(), userId, item.getItemName());
        return convertToExchangeRequestDTO(request);
    }

    @Override
    @Transactional
    public TimeBankDTO.ExchangeRequestDTO cancelExchangeRequest(Long requestId, Long userId) {
        ExchangeRequest request = exchangeRequestMapper.selectById(requestId);
        if (request == null) {
            throw new RuntimeException("兑换请求不存在");
        }

        if (!ExchangeRequest.ExchangeStatus.PENDING.getCode().equals(request.getStatus())) {
            throw new RuntimeException("只能取消待审核中的兑换请求");
        }

        request.setStatus(ExchangeRequest.ExchangeStatus.CANCELLED.getCode());
        exchangeRequestMapper.updateById(request);

        if (request.getTotalCostHours() != null) {
            TimeBankAccount account = getAccount(userId);
            timeBankAccountMapper.addHours(account.getId(), request.getTotalCostHours());
        }

        log.info("取消兑换请求: requestId={}", requestId);
        return convertToExchangeRequestDTO(request);
    }

    @Override
    public TimeBankDTO.ExchangeRequestDTO getExchangeRequestById(Long requestId) {
        ExchangeRequest request = exchangeRequestMapper.selectById(requestId);
        return request != null ? convertToExchangeRequestDTO(request) : null;
    }

    @Override
    public List<TimeBankDTO.ExchangeRequestDTO> getExchangeRequestsByUser(Long userId, String status) {
        List<ExchangeRequest> requests;

        if (status != null) {
            requests = exchangeRequestMapper.findByUserIdAndStatus(userId, status);
        } else {
            requests = exchangeRequestMapper.findByUserId(userId);
        }

        return requests.stream().map(this::convertToExchangeRequestDTO).collect(Collectors.toList());
    }

    @Override
    public List<TimeBankDTO.ExchangeItemDTO> getExchangeItems(String category, String status) {
        List<ExchangeItem> items;

        LambdaQueryWrapper<ExchangeItem> wrapper = new LambdaQueryWrapper<ExchangeItem>()
                .eq(ExchangeItem::getIsDeleted, false)
                .orderByAsc(ExchangeItem::getSortOrder);

        if (StringUtils.hasText(category)) {
            wrapper.eq(ExchangeItem::getCategory, category);
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(ExchangeItem::getStatus, status);
        } else {
            wrapper.eq(ExchangeItem::getStatus, "active");
        }

        items = exchangeItemMapper.selectList(wrapper);
        return items.stream().map(this::convertToExchangeItemDTO).collect(Collectors.toList());
    }

    @Override
    public TimeBankDTO.ExchangeItemDTO getExchangeItemById(Long itemId) {
        ExchangeItem item = exchangeItemMapper.selectById(itemId);
        return item != null ? convertToExchangeItemDTO(item) : null;
    }

    @Override
    public TimeBankDTO.StatisticDTO getStatistics() {
        TimeBankDTO.StatisticDTO stats = new TimeBankDTO.StatisticDTO();

        stats.setTotalAccounts(timeBankAccountMapper.selectCount(
                new LambdaQueryWrapper<TimeBankAccount>()
                        .eq(TimeBankAccount::getIsDeleted, false)
        ));

        stats.setTotalServicesProvided((long) serviceRecordMapper.selectCount(
                new LambdaQueryWrapper<ServiceRecord>()
                        .eq(ServiceRecord::getStatus, "verified")
                        .eq(ServiceRecord::getIsDeleted, false)
        );

        stats.setTotalTransactions(timeBankTransactionMapper.selectCount(
                new LambdaQueryWrapper<TimeBankTransaction>()
                        .eq(TimeBankTransaction::getIsDeleted, false)
        ));

        stats.setTotalBlocks(blockMapper.selectCount(
                new LambdaQueryWrapper<Block>()
                        .eq(Block::getIsDeleted, false)
        ));

        return stats;
    }

    @Override
    public Map<String, Object> getStatisticsByDateRange(LocalDate startDate, LocalDate endDate) {
        Map<String, Object> stats = new LinkedHashMap<>();

        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(23, 59, 59);

        List<ServiceRecord> services = serviceRecordMapper.selectList(
                new LambdaQueryWrapper<ServiceRecord>()
                        .between(ServiceRecord::getCreatedAt, start, end)
                        .eq(ServiceRecord::getIsDeleted, false)
        );

        List<TimeBankTransaction> transactions = timeBankTransactionMapper.selectList(
                new LambdaQueryWrapper<TimeBankTransaction>()
                        .between(TimeBankTransaction::getTimestamp, start, end)
                        .eq(TimeBankTransaction::getIsDeleted, false)
        );

        stats.put("serviceCount", services.size());
        stats.put("transactionCount", transactions.size());

        BigDecimal totalHours = transactions.stream()
                .filter(t -> t.getAmountHours() != null)
                .map(TimeBankTransaction::getAmountHours)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        stats.put("totalHours", totalHours);

        Map<String, Long> serviceTypeDist = services.stream()
                .filter(s -> s.getServiceType() != null)
                .collect(Collectors.groupingBy(ServiceRecord::getServiceType, Collectors.counting()));
        stats.put("serviceTypeDistribution", serviceTypeDist);

        return stats;
    }

    @Override
    @Transactional
    public void initServiceTypes() {
        List<ServiceType> existing = serviceTypeMapper.selectList(
                new LambdaQueryWrapper<ServiceType>().last("LIMIT 1")
        );

        if (!CollectionUtils.isEmpty(existing)) {
            log.info("服务类型已存在，跳过初始化");
            return;
        }

        List<ServiceType> types = Arrays.asList(
                createServiceType("elderly_care", "老人陪护", ServiceType.ServiceCategory.CARE, 1),
                createServiceType("medical_escort", "就医陪同", ServiceType.ServiceCategory.MEDICAL, 2),
                createServiceType("housework", "家务帮助", ServiceType.ServiceCategory.HOUSEKEEPING, 3),
                createServiceType("shopping", "购物帮忙", ServiceType.ServiceCategory.TRANSPORT, 4),
                createServiceType("tech_help", "科技帮助", ServiceType.ServiceCategory.TECHNOLOGY, 5),
                createServiceType("companion", "聊天陪伴", ServiceType.ServiceCategory.SOCIAL, 6),
                createServiceType("cooking", "做饭送餐", ServiceType.ServiceCategory.COOKING, 7),
                createServiceType("gardening", "园艺打理", ServiceType.ServiceCategory.GARDENING, 8),
                createServiceType("repair", "维修服务", ServiceType.ServiceCategory.REPAIR, 9),
                createServiceType("other", "其他服务", ServiceType.ServiceCategory.OTHER, 10)
        );

        for (ServiceType type : types) {
            serviceTypeMapper.insert(type);
        }

        log.info("服务类型初始化完成");
    }

    @Override
    @Transactional
    public void initExchangeItems() {
        List<ExchangeItem> existing = exchangeItemMapper.selectList(
                new LambdaQueryWrapper<ExchangeItem>().last("LIMIT 1")
        );

        if (!CollectionUtils.isEmpty(existing)) {
            log.info("兑换物品已存在，跳过初始化");
            return;
        }

        List<ExchangeItem> items = Arrays.asList(
                createExchangeItem("massage", "1小时肩颈按摩", ExchangeItem.ItemCategory.CARE_SERVICE, BigDecimal.valueOf(2), 50, 1),
                createExchangeItem("health_check", "基础健康检查", ExchangeItem.ItemCategory.HEALTH_CHECK, BigDecimal.valueOf(3), 100, 1),
                createExchangeItem("cleaning", "家庭保洁服务", ExchangeItem.ItemCategory.HOME_SERVICE, BigDecimal.valueOf(4), 30, 1),
                createExchangeItem("transport", "出行陪同服务", ExchangeItem.ItemCategory.TRANSPORT_SERVICE, BigDecimal.valueOf(2), 50, 1),
                createExchangeItem("phone_help", "智能手机教学1小时", ExchangeItem.ItemCategory.TECHNOLOGY_HELP, BigDecimal.valueOf(1), 100, 1),
                createExchangeItem("meal_voucher", "餐厅用餐券", ExchangeItem.ItemCategory.MEAL_VOUCHER, BigDecimal.valueOf(2), 100, 1),
                createExchangeItem("movie", "电影票兑换", ExchangeItem.ItemCategory.ENTERTAINMENT, BigDecimal.valueOf(3), 50, 1),
                createExchangeItem("donation", "爱心捐赠", ExchangeItem.ItemCategory.DONATION, BigDecimal.valueOf(1), 999, 10)
        );

        for (ExchangeItem item : items) {
            exchangeItemMapper.insert(item);
        }

        log.info("兑换物品初始化完成");
    }

    @Override
    @Transactional
    public void addHours(Long userId, BigDecimal amount, String description, String referenceType, Long referenceId) {
        TimeBankAccount account = getAccount(userId);
        timeBankAccountMapper.addHours(account.getId(), amount);

        createTransaction(null, userId, amount,
                TimeBankTransaction.TransactionType.SYSTEM_CREDIT.getCode(),
                description, referenceType, referenceId);
    }

    @Override
    @Transactional
    public void subtractHours(Long userId, BigDecimal amount, String description, String referenceType, Long referenceId) {
        TimeBankAccount account = getAccount(userId);

        int result = timeBankAccountMapper.subtractHours(account.getId(), amount);
        if (result == 0) {
            throw new RuntimeException("余额不足");
        }

        createTransaction(userId, null, amount,
                TimeBankTransaction.TransactionType.SYSTEM_DEBIT.getCode(),
                description, referenceType, referenceId);
    }

    private String generateAddress(Long userId) {
        return "TB" + System.currentTimeMillis() + String.format("%04d", userId % 10000);
    }

    private String generateServiceCode() {
        return "SRV" + System.currentTimeMillis();
    }

    private String generateExchangeCode() {
        return "EXC" + System.currentTimeMillis();
    }

    private String hash(String data) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGORITHM);
            byte[] hash = digest.digest(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            log.error("哈希算法错误", e);
            return UUID.randomUUID().toString().replace("-", "");
        }
    }

    private int proofOfWork(Block block) {
        int nonce = 0;
        String target = String.join("", Collections.nCopies((int) DIFFICULTY, PREFIX);

        while (true) {
            block.setNonce(nonce);
            String hash = calculateBlockHash(block);
            if (hash.startsWith(target)) {
                return nonce;
            }
            nonce++;
        }
    }

    private String calculateBlockHash(Block block) {
        String data = String.format("%d_%s_%s_%s_%d_%s",
                block.getBlockNumber(),
                block.getPreviousHash(),
                block.getMerkleRoot(),
                block.getTimestamp().toString(),
                block.getNonce(),
                block.getTransactionCount()
        );
        return hash(data);
    }

    private String calculateMerkleRoot(List<TimeBankTransaction> transactions) {
        if (transactions.isEmpty()) {
            return hash("empty");
        }

        List<String> hashes = transactions.stream()
                .map(t -> t.getTransactionHash())
                .collect(Collectors.toList());

        while (hashes.size() > 1) {
            List<String> newHashes = new ArrayList<>();
            for (int i = 0; i < hashes.size(); i += 2) {
                String left = hashes.get(i);
                String right = (i + 1 < hashes.size()) ? hashes.get(i + 1) : left;
                newHashes.add(hash(left + right));
            }
            hashes = newHashes;
        }

        return hashes.get(0);
    }

    @Transactional
    protected TimeBankTransaction createTransaction(
            Long fromUserId, Long toUserId, BigDecimal amount,
            String type, String description, String referenceType, Long referenceId) {

        TimeBankTransaction transaction = new TimeBankTransaction();
        transaction.setTransactionHash(generateTransactionHash(fromUserId, toUserId, amount, type));
        transaction.setTransactionType(type);

        if (fromUserId != null) {
            TimeBankAccount fromAccount = getAccount(fromUserId);
            transaction.setFromAccountId(fromAccount.getId());
            transaction.setFromUserId(fromUserId);
            transaction.setFromAddress(fromAccount.getAccountAddress());
        }

        if (toUserId != null) {
            TimeBankAccount toAccount = getAccount(toUserId);
            transaction.setToAccountId(toAccount.getId());
            transaction.setToUserId(toUserId);
            transaction.setToAddress(toAccount.getAccountAddress());
        }

        transaction.setAmountHours(amount);
        transaction.setDescription(description);
        transaction.setReferenceType(referenceType);
        transaction.setReferenceId(referenceId);
        transaction.setStatus(TimeBankTransaction.TransactionStatus.PENDING.getCode());
        transaction.setTimestamp(LocalDateTime.now());
        transaction.setVersion(1);

        timeBankTransactionMapper.insert(transaction);

        pendingTransactions.offer(transaction);

        return transaction;
    }

    private ServiceType createServiceType(String code, String name, ServiceType.ServiceCategory category, int sortOrder) {
        ServiceType type = new ServiceType();
        type.setTypeCode(code);
        type.setTypeName(name);
        type.setCategory(category.getCode());
        type.setCategoryName(category.getName());
        type.setDefaultHoursPerUnit(BigDecimal.ONE);
        type.setUnit("小时");
        type.setSortOrder(sortOrder);
        type.setIsActive(true);
        type.setRequiresVerification(true);
        return type;
    }

    private ExchangeItem createExchangeItem(String code, String name, ExchangeItem.ItemCategory category,
                                            BigDecimal cost, Integer stock, Integer limit) {
        ExchangeItem item = new ExchangeItem();
        item.setItemCode(code);
        item.setItemName(name);
        item.setCategory(category.getCode());
        item.setCategoryName(category.getName());
        item.setCostHours(cost);
        item.setOriginalCostHours(cost);
        item.setStock(stock);
        item.setTotalStock(stock);
        item.setExchangeLimit(limit);
        item.setDailyLimit(limit);
        item.setMonthlyLimit(limit * 3);
        item.setStatus(ExchangeItem.ItemStatus.ACTIVE.getCode());
        item.setSortOrder(0);
        return item;
    }

    private TimeBankDTO.ServiceRecordDTO convertToServiceDTO(ServiceRecord record) {
        TimeBankDTO.ServiceRecordDTO dto = new TimeBankDTO.ServiceRecordDTO();
        dto.setId(record.getId());
        dto.setServiceCode(record.getServiceCode());
        dto.setProviderId(record.getProviderId());
        dto.setReceiverId(record.getReceiverId());
        dto.setServiceType(record.getServiceType());
        dto.setServiceTypeName(record.getServiceTypeName());
        dto.setTitle(record.getTitle());
        dto.setDescription(record.getDescription());
        dto.setScheduledAt(record.getScheduledAt());
        dto.setStartedAt(record.getStartedAt());
        dto.setCompletedAt(record.getCompletedAt());
        dto.setActualHours(record.getActualHours());
        dto.setAgreedHours(record.getAgreedHours());
        dto.setLocation(record.getLocation());
        dto.setAddress(record.getAddress());
        dto.setStatus(record.getStatus());
        dto.setStatusName(STATUS_NAMES.get(record.getStatus()));
        dto.setProviderNotes(record.getProviderNotes());
        dto.setReceiverNotes(record.getReceiverNotes());
        dto.setProviderRating(record.getProviderRating());
        dto.setProviderFeedback(record.getProviderFeedback());
        dto.setReceiverRating(record.getReceiverRating());
        dto.setReceiverFeedback(record.getReceiverFeedback());
        dto.setTransactionHash(record.getTransactionHash());
        dto.setBlockId(record.getBlockId());
        dto.setCreatedAt(record.getCreatedAt());

        if (record.getProviderId() != null) {
            User provider = userMapper.selectById(record.getProviderId());
            if (provider != null) {
                dto.setProviderName(provider.getNickname() != null ? provider.getNickname() : provider.getUsername());
            }
        }

        if (record.getReceiverId() != null) {
            User receiver = userMapper.selectById(record.getReceiverId());
            if (receiver != null) {
                dto.setReceiverName(receiver.getNickname() != null ? receiver.getNickname() : receiver.getUsername());
            }
        }

        return dto;
    }

    private TimeBankDTO.TransactionDTO convertToTransactionDTO(TimeBankTransaction transaction) {
        TimeBankDTO.TransactionDTO dto = new TimeBankDTO.TransactionDTO();
        dto.setId(transaction.getId());
        dto.setTransactionHash(transaction.getTransactionHash());
        dto.setBlockId(transaction.getBlockId());
        dto.setTransactionType(transaction.getTransactionType());
        dto.setTransactionTypeName(getTransactionTypeName(transaction.getTransactionType()));
        dto.setFromUserId(transaction.getFromUserId());
        dto.setToUserId(transaction.getToUserId());
        dto.setAmountHours(transaction.getAmountHours());
        dto.setDescription(transaction.getDescription());
        dto.setReferenceType(transaction.getReferenceType());
        dto.setReferenceId(transaction.getReferenceId());
        dto.setStatus(transaction.getStatus());
        dto.setTimestamp(transaction.getTimestamp());
        dto.setCreatedAt(transaction.getCreatedAt());

        if (transaction.getFromUserId() != null) {
            User from = userMapper.selectById(transaction.getFromUserId());
            if (from != null) {
                dto.setFromUserName(from.getNickname() != null ? from.getNickname() : from.getUsername());
            }
        }

        if (transaction.getToUserId() != null) {
            User to = userMapper.selectById(transaction.getToUserId());
            if (to != null) {
                dto.setToUserName(to.getNickname() != null ? to.getNickname() : to.getUsername());
            }
        }

        return dto;
    }

    private String getTransactionTypeName(String type) {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("service_payment", "服务结算");
        names.put("service_refund", "服务退款");
        names.put("donation", "捐赠");
        names.put("transfer", "转账");
        names.put("exchange", "兑换");
        names.put("bonus", "奖励");
        names.put("penalty", "罚款");
        names.put("system_credit", "系统入账");
        names.put("system_debit", "系统出账");
        return names.getOrDefault(type, type);
    }

    private TimeBankDTO.BlockDTO convertToBlockDTO(Block block) {
        TimeBankDTO.BlockDTO dto = new TimeBankDTO.BlockDTO();
        dto.setId(block.getId());
        dto.setBlockNumber(block.getBlockNumber());
        dto.setHash(block.getHash());
        dto.setPreviousHash(block.getPreviousHash());
        dto.setMerkleRoot(block.getMerkleRoot());
        dto.setNonce(block.getNonce());
        dto.setDifficulty(block.getDifficulty());
        dto.setTransactionCount(block.getTransactionCount());
        dto.setMinerId(block.getMinerId());
        dto.setMiningReward(block.getMiningReward());
        dto.setTimestamp(block.getTimestamp());
        dto.setStatus(block.getStatus());

        if (block.getMinerId() != null && block.getMinerId() > 0) {
            User miner = userMapper.selectById(block.getMinerId());
            if (miner != null) {
                dto.setMinerName(miner.getNickname() != null ? miner.getNickname() : miner.getUsername());
            }
        }

        if (StringUtils.hasText(block.getTransactions())) {
            try {
                List<TimeBankTransaction> txs = JSON.parseArray(block.getTransactions(), TimeBankTransaction.class);
                dto.setTransactions(txs.stream().map(this::convertToTransactionDTO).collect(Collectors.toList()));
            } catch (Exception e) {
                log.warn("解析交易列表失败", e);
            }
        }

        return dto;
    }

    private TimeBankDTO.BlockSimpleDTO convertToBlockSimpleDTO(Block block) {
        TimeBankDTO.BlockSimpleDTO dto = new TimeBankDTO.BlockSimpleDTO();
        dto.setBlockNumber(block.getBlockNumber());
        dto.setHash(block.getHash());
        dto.setPreviousHash(block.getPreviousHash());
        dto.setTransactionCount(block.getTransactionCount());
        dto.setTimestamp(block.getTimestamp());
        return dto;
    }

    private TimeBankDTO.ExchangeItemDTO convertToExchangeItemDTO(ExchangeItem item) {
        TimeBankDTO.ExchangeItemDTO dto = new TimeBankDTO.ExchangeItemDTO();
        dto.setId(item.getId());
        dto.setItemCode(item.getItemCode());
        dto.setItemName(item.getItemName());
        dto.setCategory(item.getCategory());
        dto.setCategoryName(item.getCategoryName());
        dto.setDescription(item.getDescription());
        dto.setImageUrl(item.getImageUrl());
        dto.setCostHours(item.getCostHours());
        dto.setOriginalCostHours(item.getOriginalCostHours());
        dto.setStock(item.getStock());
        dto.setTotalStock(item.getTotalStock());
        dto.setExchangeLimit(item.getExchangeLimit());
        dto.setDailyLimit(item.getDailyLimit());
        dto.setMonthlyLimit(item.getMonthlyLimit());
        dto.setStatus(item.getStatus());
        dto.setStatusName(getExchangeStatusName(item.getStatus()));
        dto.setValidFrom(item.getValidFrom());
        dto.setValidTo(item.getValidTo());
        dto.setProvider(item.getProvider());
        dto.setTerms(item.getTerms());
        return dto;
    }

    private String getExchangeStatusName(String status) {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("active", "可兑换");
        names.put("inactive", "不可兑换");
        names.put("out_of_stock", "已售罄");
        names.put("expired", "已过期");
        names.put("coming_soon", "即将上架");
        return names.getOrDefault(status, status);
    }

    private TimeBankDTO.ExchangeRequestDTO convertToExchangeRequestDTO(ExchangeRequest request) {
        TimeBankDTO.ExchangeRequestDTO dto = new TimeBankDTO.ExchangeRequestDTO();
        dto.setId(request.getId());
        dto.setRequestCode(request.getRequestCode());
        dto.setUserId(request.getUserId());
        dto.setItemId(request.getItemId());
        dto.setItemCode(request.getItemCode());
        dto.setItemName(request.getItemName());
        dto.setQuantity(request.getQuantity());
        dto.setCostHours(request.getCostHours());
        dto.setTotalCostHours(request.getTotalCostHours());
        dto.setStatus(request.getStatus());
        dto.setStatusName(getExchangeRequestStatusName(request.getStatus()));
        dto.setRejectReason(request.getRejectReason());
        dto.setConfirmedAt(request.getConfirmedAt());
        dto.setDeliveredAt(request.getDeliveredAt());
        dto.setDeliveryNotes(request.getDeliveryNotes());
        dto.setRecipientName(request.getRecipientName());
        dto.setRecipientPhone(request.getRecipientPhone());
        dto.setDeliveryAddress(request.getDeliveryAddress());
        dto.setTransactionHash(request.getTransactionHash());
        dto.setCreatedAt(request.getCreatedAt());

        if (request.getUserId() != null) {
            User user = userMapper.selectById(request.getUserId());
            if (user != null) {
                dto.setUserName(user.getNickname() != null ? user.getNickname() : user.getUsername());
            }
        }

        return dto;
    }

    private String getExchangeRequestStatusName(String status) {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("pending", "待审核");
        names.put("approved", "已批准");
        names.put("rejected", "已拒绝");
        names.put("delivering", "配送中");
        names.put("completed", "已完成");
        names.put("cancelled", "已取消");
        return names.getOrDefault(status, status);
    }

    private List<TimeBankDTO.ServiceRecordDTO> getRecentServices(Long userId, int limit) {
        List<ServiceRecord> records = serviceRecordMapper.findByUserId(userId);
        return records.stream()
                .limit(limit)
                .map(this::convertToServiceDTO)
                .collect(Collectors.toList());
    }

    private List<TimeBankDTO.TransactionDTO> getRecentTransactions(Long userId, int limit) {
        return getTransactionsByUser(userId, null, limit);
    }

    private double round(double value, int places) {
        if (places < 0) throw new IllegalArgumentException();

        BigDecimal bd = BigDecimal.valueOf(value);
        bd = bd.setScale(places, RoundingMode.HALF_UP);
        return bd.doubleValue();
    }
}
