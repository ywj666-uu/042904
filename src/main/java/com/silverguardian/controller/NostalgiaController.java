package com.silverguardian.controller;

import com.silverguardian.common.Result;
import com.silverguardian.common.UserContext;
import com.silverguardian.dto.MemoryGraphDTO;
import com.silverguardian.dto.NostalgiaPromptDTO;
import com.silverguardian.entity.MemoryNode;
import com.silverguardian.service.MemoryGraphService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Api(tags = "怀旧疗法API")
@RestController
@RequestMapping("/api/nostalgia")
@RequiredArgsConstructor
public class NostalgiaController {

    private final MemoryGraphService memoryGraphService;

    @ApiOperation("获取用户记忆图谱")
    @GetMapping("/graph")
    public Result<MemoryGraphDTO> getMemoryGraph(
            @ApiParam("年代筛选，如1970表示1970年代") @RequestParam(required = false) Integer decade) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        MemoryGraphDTO graph;
        if (decade != null) {
            graph = memoryGraphService.getMemoryGraphByDecade(userId, decade);
        } else {
            graph = memoryGraphService.getMemoryGraph(userId);
        }

        return Result.success(graph);
    }

    @ApiOperation("获取记忆图谱统计")
    @GetMapping("/graph/stats")
    public Result<Map<String, Object>> getGraphStats() {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        Map<String, Object> stats = new HashMap<>();
        stats.put("totalNodes", memoryGraphService.getTotalNodes(userId));
        stats.put("totalEdges", memoryGraphService.getTotalEdges(userId));
        stats.put("decadeDistribution", memoryGraphService.getDecadeDistribution(userId));
        stats.put("emotionDistribution", memoryGraphService.getEmotionDistribution(userId));

        return Result.success(stats);
    }

    @ApiOperation("添加记忆节点")
    @PostMapping("/memory")
    public Result<MemoryNode> addMemoryNode(@RequestBody MemoryGraphDTO.MemoryNodeDTO nodeDTO) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        MemoryNode node = memoryGraphService.addMemoryNode(userId, nodeDTO);
        return Result.success(node);
    }

    @ApiOperation("更新记忆节点")
    @PutMapping("/memory/{nodeId}")
    public Result<MemoryNode> updateMemoryNode(
            @PathVariable Long nodeId,
            @RequestBody MemoryGraphDTO.MemoryNodeDTO nodeDTO) {
        try {
            MemoryNode node = memoryGraphService.updateMemoryNode(nodeId, nodeDTO);
            return Result.success(node);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        }
    }

    @ApiOperation("删除记忆节点")
    @DeleteMapping("/memory/{nodeId}")
    public Result<Void> deleteMemoryNode(@PathVariable Long nodeId) {
        memoryGraphService.deleteMemoryNode(nodeId);
        return Result.success();
    }

    @ApiOperation("搜索记忆")
    @GetMapping("/memory/search")
    public Result<List<MemoryNode>> searchMemories(
            @ApiParam("搜索关键词") @RequestParam String keyword) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        List<MemoryNode> nodes = memoryGraphService.searchMemories(userId, keyword);
        return Result.success(nodes);
    }

    @ApiOperation("获取相关记忆")
    @GetMapping("/memory/{nodeId}/related")
    public Result<List<MemoryNode>> getRelatedMemories(@PathVariable Long nodeId) {
        List<MemoryNode> nodes = memoryGraphService.findRelatedMemories(nodeId);
        return Result.success(nodes);
    }

    @ApiOperation("生成AI引导语")
    @PostMapping("/prompt/next")
    public Result<NostalgiaPromptDTO> generateNextPrompt(
            @ApiParam("当前上下文") @RequestParam(required = false) String currentContext,
            @ApiParam("用户回应") @RequestParam(required = false) String userResponse) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        NostalgiaPromptDTO prompt = memoryGraphService.generateNextPrompt(userId, currentContext, userResponse);
        return Result.success(prompt);
    }

    @ApiOperation("按年代生成引导语")
    @GetMapping("/prompt/by-decade")
    public Result<NostalgiaPromptDTO> generatePromptByDecade(
            @ApiParam("目标年代，如1970") @RequestParam Integer decade) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        NostalgiaPromptDTO prompt = memoryGraphService.generatePromptByDecade(userId, decade);
        return Result.success(prompt);
    }

    @ApiOperation("按主题生成引导语")
    @GetMapping("/prompt/by-topic")
    public Result<NostalgiaPromptDTO> generatePromptByTopic(
            @ApiParam("主题，如'三大件'") @RequestParam String topic) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        NostalgiaPromptDTO prompt = memoryGraphService.generatePromptByTopic(userId, topic);
        return Result.success(prompt);
    }

    @ApiOperation("获取时代背景数据")
    @GetMapping("/era-context")
    public Result<List<Map<String, Object>>> getEraContext(
            @ApiParam("年代，如1970") @RequestParam Integer decade,
            @ApiParam("分类，如'music'") @RequestParam(required = false) String category) {
        List<Map<String, Object>> contexts = memoryGraphService.getEraContext(decade, category);
        return Result.success(contexts);
    }

    @ApiOperation("初始化时代背景数据")
    @PostMapping("/era-context/init")
    public Result<String> initEraContext() {
        memoryGraphService.initEraContextData();
        return Result.success("时代背景数据初始化完成");
    }

    @ApiOperation("记录互动中的记忆")
    @PostMapping("/record-memory")
    public Result<Void> recordMemory(
            @ApiParam("内容") @RequestParam String content,
            @ApiParam("情感标签") @RequestParam(required = false) String emotionTag,
            @ApiParam("年代") @RequestParam(required = false) Integer decade) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        memoryGraphService.recordMemoryFromInteraction(userId, content, emotionTag, decade);
        return Result.success();
    }

    @ApiOperation("添加记忆关联边")
    @PostMapping("/edge")
    public Result<Void> addMemoryEdge(@RequestBody MemoryGraphDTO.MemoryEdgeDTO edgeDTO) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        memoryGraphService.addMemoryEdge(userId, edgeDTO);
        return Result.success();
    }

    @ApiOperation("删除记忆关联边")
    @DeleteMapping("/edge/{edgeId}")
    public Result<Void> deleteMemoryEdge(@PathVariable Long edgeId) {
        memoryGraphService.deleteMemoryEdge(edgeId);
        return Result.success();
    }
}
