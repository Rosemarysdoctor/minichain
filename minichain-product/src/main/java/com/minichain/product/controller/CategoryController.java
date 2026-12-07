package com.minichain.product.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.BizException;
import com.minichain.common.Result;
import com.minichain.product.entity.Category;
import com.minichain.product.mapper.CategoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 类目管理 + 类目树
 */
@RestController
@RequestMapping("/category")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryMapper categoryMapper;

    /**
     * 类目扁平列表（供下拉框使用，返回所有类目含层级）
     */
    @GetMapping("/list")
    public Result<List<Category>> list() {
        List<Category> all = categoryMapper.selectList(
                Wrappers.<Category>lambdaQuery().orderByAsc(Category::getLevel).orderByAsc(Category::getSort));
        return Result.ok(all);
    }

    /**
     * 类目树（递归组装）
     */
    @GetMapping("/tree")
    public Result<List<Map<String, Object>>> tree() {
        List<Category> all = categoryMapper.selectList(null);
        List<Map<String, Object>> nodes = all.stream().map(this::toNode).collect(Collectors.toList());

        // 组装：parentId -> children
        Map<Long, List<Map<String, Object>>> childrenMap = nodes.stream()
                .filter(n -> n.get("parentId") != null && (Long) n.get("parentId") != 0)
                .collect(Collectors.groupingBy(n -> (Long) n.get("parentId")));
        nodes.forEach(n -> n.put("children", childrenMap.getOrDefault(n.get("id"), List.of())));

        // 根节点（parentId = 0 或 null）
        List<Map<String, Object>> tree = nodes.stream()
                .filter(n -> n.get("parentId") == null || (Long) n.get("parentId") == 0)
                .collect(Collectors.toList());
        return Result.ok(tree);
    }

    private Map<String, Object> toNode(Category c) {
        Map<String, Object> n = new java.util.HashMap<>();
        n.put("id", c.getId());
        n.put("name", c.getName());
        n.put("parentId", c.getParentId());
        n.put("level", c.getLevel());
        n.put("sort", c.getSort());
        return n;
    }

    @PostMapping
    public Result<Void> save(@RequestBody Category category) {
        categoryMapper.insert(category);
        return Result.ok();
    }

    @PostMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody Category category) {
        category.setId(id);
        categoryMapper.updateById(category);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        // TODO 校验类目下是否存在 SKU / 子类目后再允许删除
        long childCount = categoryMapper.selectCount(
                Wrappers.<Category>lambdaQuery().eq(Category::getParentId, id));
        if (childCount > 0) {
            throw new BizException("存在子类目，不允许删除");
        }
        categoryMapper.deleteById(id);
        return Result.ok();
    }
}
