package com.yinfa.silverguardian.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yinfa.silverguardian.dto.DiaryDTO;
import com.yinfa.silverguardian.entity.Diary;
import com.yinfa.silverguardian.entity.User;
import com.yinfa.silverguardian.exception.BusinessException;
import com.yinfa.silverguardian.mapper.DiaryMapper;
import com.yinfa.silverguardian.mapper.UserMapper;
import com.yinfa.silverguardian.service.DiaryService;
import com.yinfa.silverguardian.util.UserContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class DiaryServiceImpl extends ServiceImpl<DiaryMapper, Diary> implements DiaryService {

    @Resource
    private UserMapper userMapper;

    @Autowired(required = false)
    private com.yinfa.silverguardian.service.EmotionAnalysisService emotionAnalysisService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Diary publishDiary(DiaryDTO dto) {
        Long userId = UserContext.getUserId();

        Diary diary = new Diary();
        diary.setUserId(userId);
        diary.setTitle(StringUtils.hasText(dto.getTitle()) ? dto.getTitle() : "日记 " + System.currentTimeMillis());
        diary.setContent(dto.getContent());
        diary.setMood(dto.getMood() != null ? dto.getMood() : 2);
        diary.setVoiceUrl(dto.getVoiceUrl());
        diary.setVoiceDuration(dto.getVoiceDuration());
        diary.setIsPublic(dto.getIsPublic() != null ? dto.getIsPublic() : 0);
        diary.setStatus(1);

        this.save(diary);

        log.info("用户发布日记: userId={}, diaryId={}", userId, diary.getId());

        // 异步执行情感分析
        asyncAnalyzeEmotion(diary);

        return diary;
    }

    @Override
    public Page<Diary> getMyDiaries(Integer pageNum, Integer pageSize) {
        Long userId = UserContext.getUserId();
        Page<Diary> page = new Page<>(pageNum, pageSize);
        
        LambdaQueryWrapper<Diary> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Diary::getUserId, userId)
                .eq(Diary::getStatus, 1)
                .orderByDesc(Diary::getCreateTime);
        
        Page<Diary> result = this.page(page, wrapper);
        fillUserInfo(result.getRecords());
        return result;
    }

    @Override
    public Page<Diary> getPublicDiaries(Integer pageNum, Integer pageSize, String keyword) {
        Page<Diary> page = new Page<>(pageNum, pageSize);
        
        LambdaQueryWrapper<Diary> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Diary::getIsPublic, 1)
                .eq(Diary::getStatus, 1);
        
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w
                    .like(Diary::getTitle, keyword)
                    .or()
                    .like(Diary::getContent, keyword)
            );
        }
        
        wrapper.orderByDesc(Diary::getCreateTime);
        
        Page<Diary> result = this.page(page, wrapper);
        fillUserInfo(result.getRecords());
        return result;
    }

    @Override
    public Diary getDiaryDetail(Long id) {
        Diary diary = this.getById(id);
        if (diary == null || diary.getStatus() == 0) {
            throw new BusinessException("日记不存在或已删除");
        }

        Long userId = UserContext.getUserId();
        if (diary.getIsPublic() == 0 && !diary.getUserId().equals(userId)) {
            throw new BusinessException("无权查看该日记");
        }

        fillUserInfo(diary);
        return diary;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDiary(Long id, DiaryDTO dto) {
        Long userId = UserContext.getUserId();
        Diary diary = this.getById(id);

        if (diary == null || !diary.getUserId().equals(userId)) {
            throw new BusinessException("日记不存在或无权操作");
        }

        if (StringUtils.hasText(dto.getTitle())) {
            diary.setTitle(dto.getTitle());
        }
        if (StringUtils.hasText(dto.getContent())) {
            diary.setContent(dto.getContent());
        }
        if (dto.getMood() != null) {
            diary.setMood(dto.getMood());
        }
        if (dto.getVoiceUrl() != null) {
            diary.setVoiceUrl(dto.getVoiceUrl());
        }
        if (dto.getVoiceDuration() != null) {
            diary.setVoiceDuration(dto.getVoiceDuration());
        }
        if (dto.getIsPublic() != null) {
            diary.setIsPublic(dto.getIsPublic());
        }

        this.updateById(diary);

        // 内容有变化时重新分析情感
        if (StringUtils.hasText(dto.getContent())) {
            asyncAnalyzeEmotion(diary);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDiary(Long id) {
        Long userId = UserContext.getUserId();
        Diary diary = this.getById(id);

        if (diary == null || !diary.getUserId().equals(userId)) {
            throw new BusinessException("日记不存在或无权操作");
        }

        this.removeById(id);
    }

    @Override
    public Page<Diary> getUserDiaries(Long userId, Integer pageNum, Integer pageSize) {
        Page<Diary> page = new Page<>(pageNum, pageSize);
        
        LambdaQueryWrapper<Diary> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Diary::getUserId, userId)
                .eq(Diary::getIsPublic, 1)
                .eq(Diary::getStatus, 1)
                .orderByDesc(Diary::getCreateTime);
        
        Page<Diary> result = this.page(page, wrapper);
        fillUserInfo(result.getRecords());
        return result;
    }

    private void fillUserInfo(Diary diary) {
        if (diary == null) return;
        User user = userMapper.selectById(diary.getUserId());
        if (user != null) {
            diary.setAuthorNickname(user.getNickname());
            diary.setAuthorAvatar(user.getAvatar());
        }
    }

    private void fillUserInfo(List<Diary> diaries) {
        if (diaries == null || diaries.isEmpty()) return;
        
        List<Long> userIds = diaries.stream()
                .map(Diary::getUserId)
                .distinct()
                .collect(Collectors.toList());
        
        if (userIds.isEmpty()) return;
        
        List<User> users = userMapper.selectBatchIds(userIds);
        java.util.Map<Long, User> userMap = users.stream()
                .collect(Collectors.toMap(User::getId, u -> u));
        
        for (Diary diary : diaries) {
            User user = userMap.get(diary.getUserId());
            if (user != null) {
                diary.setAuthorNickname(user.getNickname());
                diary.setAuthorAvatar(user.getAvatar());
            }
        }
    }

    @Async
    public void asyncAnalyzeEmotion(Diary diary) {
        if (emotionAnalysisService != null) {
            try {
                // 分析文本情感
                if (StringUtils.hasText(diary.getContent())) {
                    emotionAnalysisService.analyzeText(
                            diary.getUserId(),
                            diary.getContent(),
                            1,  // sourceType = 日记
                            diary.getId()
                    );
                }
                
                // 分析语音情感
                if (StringUtils.hasText(diary.getVoiceUrl())) {
                    emotionAnalysisService.analyzeVoice(
                            diary.getUserId(),
                            diary.getVoiceUrl(),
                            1,  // sourceType = 日记
                            diary.getId()
                    );
                }
            } catch (Exception e) {
                log.error("情感分析异常: diaryId={}", diary.getId(), e);
            }
        }
    }
}
