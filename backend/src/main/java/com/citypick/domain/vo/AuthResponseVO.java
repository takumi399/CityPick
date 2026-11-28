package com.citypick.domain.vo;

public class AuthResponseVO {
    private String token;
    private UserSummaryVO user;

    public AuthResponseVO() {}

    public AuthResponseVO(String token, UserSummaryVO user) {
        this.token = token;
        this.user = user;
    }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public UserSummaryVO getUser() { return user; }
    public void setUser(UserSummaryVO user) { this.user = user; }
}
