package com.graduation.mentor.controller;

import com.graduation.mentor.common.R;
import com.graduation.mentor.service.TodoService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 待办计数接口。
 *
 * <p>侧边栏角标专用：轻量、无副作用、可按需轮询。故意不塞进 {@code /report/my-dashboard}——
 * 那个接口会连带跑词云分词，拿它算一个角标数字属于"为了一个数拉整页数据"。
 */
@RestController
@RequestMapping("/api/todo")
@RequiredArgsConstructor
public class TodoController {

    private final TodoService todoService;

    @GetMapping("/counts")
    public R<Map<String, Long>> counts() {
        return R.ok(todoService.counts());
    }
}
