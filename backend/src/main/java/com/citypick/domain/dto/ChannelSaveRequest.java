package com.citypick.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ChannelSaveRequest {
    @NotBlank(message = "频道名称不能为空")
    @Size(max = 40, message = "频道名称不能超过 40 个字符")
    private String name;

    @NotBlank(message = "频道编码不能为空")
    @Size(max = 40, message = "频道编码不能超过 40 个字符")
    private String code;

    @Size(max = 200, message = "频道描述不能超过 200 个字符")
    private String description;

    private Integer sortOrder;
    private Boolean enabled;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
}
