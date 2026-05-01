package com.yinfa.silverguardian.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yinfa.silverguardian.dto.GuardianContactDTO;
import com.yinfa.silverguardian.entity.GuardianContact;
import com.yinfa.silverguardian.exception.BusinessException;
import com.yinfa.silverguardian.mapper.GuardianContactMapper;
import com.yinfa.silverguardian.service.GuardianContactService;
import com.yinfa.silverguardian.util.UserContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Slf4j
@Service
public class GuardianContactServiceImpl extends ServiceImpl<GuardianContactMapper, GuardianContact> implements GuardianContactService {

    @Override
    public List<GuardianContact> getMyContacts() {
        Long userId = UserContext.getUserId();
        LambdaQueryWrapper<GuardianContact> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(GuardianContact::getUserId, userId)
                .orderByDesc(GuardianContact::getIsPrimary)
                .orderByAsc(GuardianContact::getCreateTime);
        return this.list(wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addContact(GuardianContactDTO dto) {
        Long userId = UserContext.getUserId();

        if (dto.getIsPrimary() != null && dto.getIsPrimary() == 1) {
            LambdaQueryWrapper<GuardianContact> updateWrapper = new LambdaQueryWrapper<>();
            updateWrapper.eq(GuardianContact::getUserId, userId)
                    .eq(GuardianContact::getIsPrimary, 1);
            GuardianContact oldPrimary = this.getOne(updateWrapper);
            if (oldPrimary != null) {
                oldPrimary.setIsPrimary(0);
                this.updateById(oldPrimary);
            }
        }

        GuardianContact contact = new GuardianContact();
        contact.setUserId(userId);
        contact.setGuardianName(dto.getGuardianName());
        contact.setGuardianPhone(dto.getGuardianPhone());
        contact.setGuardianRelation(StringUtils.hasText(dto.getGuardianRelation()) ? dto.getGuardianRelation() : "其他");
        contact.setIsPrimary(dto.getIsPrimary() != null ? dto.getIsPrimary() : 0);

        this.save(contact);
        log.info("添加监护人联系人成功: userId={}, contactName={}", userId, dto.getGuardianName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateContact(Long id, GuardianContactDTO dto) {
        Long userId = UserContext.getUserId();
        GuardianContact contact = this.getById(id);

        if (contact == null || !contact.getUserId().equals(userId)) {
            throw new BusinessException("联系人不存在或无权操作");
        }

        if (dto.getIsPrimary() != null && dto.getIsPrimary() == 1 && contact.getIsPrimary() != 1) {
            LambdaQueryWrapper<GuardianContact> updateWrapper = new LambdaQueryWrapper<>();
            updateWrapper.eq(GuardianContact::getUserId, userId)
                    .eq(GuardianContact::getIsPrimary, 1)
                    .ne(GuardianContact::getId, id);
            GuardianContact oldPrimary = this.getOne(updateWrapper);
            if (oldPrimary != null) {
                oldPrimary.setIsPrimary(0);
                this.updateById(oldPrimary);
            }
        }

        if (StringUtils.hasText(dto.getGuardianName())) {
            contact.setGuardianName(dto.getGuardianName());
        }
        if (StringUtils.hasText(dto.getGuardianPhone())) {
            contact.setGuardianPhone(dto.getGuardianPhone());
        }
        if (StringUtils.hasText(dto.getGuardianRelation())) {
            contact.setGuardianRelation(dto.getGuardianRelation());
        }
        if (dto.getIsPrimary() != null) {
            contact.setIsPrimary(dto.getIsPrimary());
        }

        this.updateById(contact);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteContact(Long id) {
        Long userId = UserContext.getUserId();
        GuardianContact contact = this.getById(id);

        if (contact == null || !contact.getUserId().equals(userId)) {
            throw new BusinessException("联系人不存在或无权操作");
        }

        this.removeById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setPrimaryContact(Long id) {
        Long userId = UserContext.getUserId();
        GuardianContact contact = this.getById(id);

        if (contact == null || !contact.getUserId().equals(userId)) {
            throw new BusinessException("联系人不存在或无权操作");
        }

        if (contact.getIsPrimary() == 1) {
            return;
        }

        LambdaQueryWrapper<GuardianContact> updateWrapper = new LambdaQueryWrapper<>();
        updateWrapper.eq(GuardianContact::getUserId, userId)
                .eq(GuardianContact::getIsPrimary, 1);
        GuardianContact oldPrimary = this.getOne(updateWrapper);
        if (oldPrimary != null) {
            oldPrimary.setIsPrimary(0);
            this.updateById(oldPrimary);
        }

        contact.setIsPrimary(1);
        this.updateById(contact);
    }

    @Override
    public List<GuardianContact> getPrimaryContactsByUserId(Long userId) {
        LambdaQueryWrapper<GuardianContact> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(GuardianContact::getUserId, userId)
                .eq(GuardianContact::getIsPrimary, 1);
        return this.list(wrapper);
    }
}
