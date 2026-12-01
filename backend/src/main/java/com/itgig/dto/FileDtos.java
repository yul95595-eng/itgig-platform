package com.itgig.dto;

/**
 * SPEC §6.9 文件上传响应：{url, name, size}。
 * url 为可直接访问的相对路径（/api/uploads/**，WebConfig 已映射静态资源）。
 */
public final class FileDtos {

    private FileDtos() {}

    public record FileView(String url, String name, Long size) {}
}
