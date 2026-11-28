package com.citypick.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.Tag;
import com.citypick.domain.vo.ChannelVO;
import com.citypick.domain.vo.TagVO;
import com.citypick.mapper.ChannelMapper;
import com.citypick.mapper.TagMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MetaService {

    private final ChannelMapper channelMapper;
    private final TagMapper tagMapper;

    public MetaService(ChannelMapper channelMapper, TagMapper tagMapper) {
        this.channelMapper = channelMapper;
        this.tagMapper = tagMapper;
    }

    public List<ChannelVO> listEnabledChannels() {
        List<Channel> channels = channelMapper.selectList(
                new LambdaQueryWrapper<Channel>()
                        .eq(Channel::getEnabled, true)
                        .orderByAsc(Channel::getSortOrder, Channel::getId)
        );
        return channels.stream().map(MetaService::toChannelVO).toList();
    }

    public List<TagVO> listHotTags(int limit) {
        int clamped = Math.max(1, Math.min(limit, 50));
        List<Tag> tags = tagMapper.selectList(
                new LambdaQueryWrapper<Tag>()
                        .gt(Tag::getUseCount, 0)
                        .orderByDesc(Tag::getUseCount)
                        .orderByAsc(Tag::getId)
                        .last("LIMIT " + clamped)
        );
        return tags.stream().map(t -> {
            TagVO vo = new TagVO();
            vo.setId(t.getId());
            vo.setName(t.getName());
            vo.setUseCount(t.getUseCount());
            return vo;
        }).toList();
    }

    public static ChannelVO toChannelVO(Channel channel) {
        ChannelVO vo = new ChannelVO();
        vo.setId(channel.getId());
        vo.setName(channel.getName());
        vo.setCode(channel.getCode());
        vo.setDescription(channel.getDescription());
        vo.setSortOrder(channel.getSortOrder());
        vo.setEnabled(channel.getEnabled());
        return vo;
    }
}
