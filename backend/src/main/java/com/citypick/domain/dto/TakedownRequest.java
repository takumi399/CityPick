package com.citypick.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class TakedownRequest {
    @NotBlank(message = "下架原因不能为空")
    @Size(max = 255, message = "下架原因不能超过 255 个字符")
    private String reason;

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
