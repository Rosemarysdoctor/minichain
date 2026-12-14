package com.minichain.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * common 基础类单元测试：Result / PageResult / BizException / GlobalExceptionHandler
 */
class CommonUtilsTest {

    @Test
    @DisplayName("Result.ok：code=0，携带数据")
    void resultOk() {
        Result<String> r = Result.ok("hello");
        assertEquals(0, r.getCode());
        assertEquals("success", r.getMessage());
        assertEquals("hello", r.getData());

        Result<Void> empty = Result.ok();
        assertEquals(0, empty.getCode());
        assertNull(empty.getData());
    }

    @Test
    @DisplayName("Result.fail：默认 500，支持自定义 code")
    void resultFail() {
        Result<Void> r = Result.fail("出错了");
        assertEquals(500, r.getCode());
        assertEquals("出错了", r.getMessage());

        Result<Void> r401 = Result.fail(401, "未登录");
        assertEquals(401, r401.getCode());
        assertNull(r401.getData());
    }

    @Test
    @DisplayName("PageResult.of：total 与 records 正确封装")
    void pageResultOf() {
        PageResult<String> p = PageResult.of(100, List.of("a", "b"));
        assertEquals(100, p.getTotal());
        assertEquals(2, p.getRecords().size());
        assertEquals("a", p.getRecords().get(0));
    }

    @Test
    @DisplayName("BizException：默认 code=500，可指定业务码")
    void bizExceptionCodes() {
        BizException e1 = new BizException("普通错误");
        assertEquals(500, e1.getCode());
        assertEquals("普通错误", e1.getMessage());

        BizException e2 = new BizException(403, "禁止访问");
        assertEquals(403, e2.getCode());
    }

    @Test
    @DisplayName("GlobalExceptionHandler：BizException 透传 code/message，系统异常兜底 500")
    void globalExceptionHandler() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        Result<Void> biz = handler.handleBiz(new BizException(403, "无权限"));
        assertEquals(403, biz.getCode());
        assertEquals("无权限", biz.getMessage());

        Result<Void> sys = handler.handleOther(new RuntimeException("boom"));
        assertEquals(500, sys.getCode());
        assertEquals("系统繁忙，请稍后重试", sys.getMessage());
        // 系统异常不向前端泄露内部错误细节
        assertFalse(sys.getMessage().contains("boom"));
    }
}
