package com.citypick.controller;

import com.citypick.common.ApiResponse;
import com.citypick.domain.vo.ChannelVO;
import com.citypick.domain.vo.TagVO;
import com.citypick.service.MetaService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class MetaController {

    private final MetaService metaService;

    public MetaController(MetaService metaService) {
        this.metaService = metaService;
    }

    @GetMapping("/channels")
    public ApiResponse<List<ChannelVO>> getChannels() {
        return ApiResponse.ok(metaService.listEnabledChannels());
    }

    @GetMapping("/tags/hot")
    public ApiResponse<List<TagVO>> getHotTags(@RequestParam(defaultValue = "15") int limit) {
        return ApiResponse.ok(metaService.listHotTags(limit));
    }
}
