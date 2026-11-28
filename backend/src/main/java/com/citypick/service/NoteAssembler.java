package com.citypick.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citypick.common.TimeUtils;
import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.Note;
import com.citypick.domain.entity.NoteImage;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.NoteStatus;
import com.citypick.domain.vo.ChannelVO;
import com.citypick.domain.vo.NoteCardVO;
import com.citypick.domain.vo.NoteDetailVO;
import com.citypick.domain.vo.UserSummaryVO;
import com.citypick.mapper.ChannelMapper;
import com.citypick.mapper.NoteBookmarkMapper;
import com.citypick.mapper.NoteImageMapper;
import com.citypick.mapper.NoteLikeMapper;
import com.citypick.mapper.NoteTagMapper;
import com.citypick.mapper.UserMapper;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class NoteAssembler {

    private final UserMapper userMapper;
    private final ChannelMapper channelMapper;
    private final NoteTagMapper noteTagMapper;
    private final NoteImageMapper noteImageMapper;
    private final NoteLikeMapper noteLikeMapper;
    private final NoteBookmarkMapper noteBookmarkMapper;
    private final HotRankingService hotRankingService;

    public NoteAssembler(UserMapper userMapper,
                         ChannelMapper channelMapper,
                         NoteTagMapper noteTagMapper,
                         NoteImageMapper noteImageMapper,
                         NoteLikeMapper noteLikeMapper,
                         NoteBookmarkMapper noteBookmarkMapper,
                         HotRankingService hotRankingService) {
        this.userMapper = userMapper;
        this.channelMapper = channelMapper;
        this.noteTagMapper = noteTagMapper;
        this.noteImageMapper = noteImageMapper;
        this.noteLikeMapper = noteLikeMapper;
        this.noteBookmarkMapper = noteBookmarkMapper;
        this.hotRankingService = hotRankingService;
    }

    public List<NoteCardVO> toCardList(List<Note> notes, Long viewerId, boolean includeTakedownReason) {
        if (notes == null || notes.isEmpty()) {
            return List.of();
        }
        List<Long> noteIds = notes.stream().map(Note::getId).toList();
        Set<Long> authorIds = new HashSet<>();
        Set<Long> channelIds = new HashSet<>();
        for (Note n : notes) {
            authorIds.add(n.getAuthorId());
            channelIds.add(n.getChannelId());
        }

        Map<Long, User> userMap = new HashMap<>();
        if (!authorIds.isEmpty()) {
            for (User u : userMapper.selectBatchIds(authorIds)) {
                userMap.put(u.getId(), u);
            }
        }

        Map<Long, Channel> channelMap = new HashMap<>();
        if (!channelIds.isEmpty()) {
            for (Channel c : channelMapper.selectBatchIds(channelIds)) {
                channelMap.put(c.getId(), c);
            }
        }

        Map<Long, List<String>> tagMap = new HashMap<>();
        for (NoteTagMapper.NoteTagRow row : noteTagMapper.selectTagNamesByNoteIds(noteIds)) {
            tagMap.computeIfAbsent(row.getNoteId(), k -> new ArrayList<>()).add(row.getTagName());
        }

        Set<Long> likedIds = viewerId != null
                ? new HashSet<>(noteLikeMapper.selectLikedNoteIds(viewerId, noteIds))
                : Collections.emptySet();
        Set<Long> bookmarkedIds = viewerId != null
                ? new HashSet<>(noteBookmarkMapper.selectBookmarkedNoteIds(viewerId, noteIds))
                : Collections.emptySet();

        LocalDateTime now = TimeUtils.now();
        List<NoteCardVO> result = new ArrayList<>(notes.size());
        for (Note note : notes) {
            NoteCardVO card = new NoteCardVO();
            fillCardFields(card, note, userMap.get(note.getAuthorId()), channelMap.get(note.getChannelId()),
                    tagMap.getOrDefault(note.getId(), List.of()), now, includeTakedownReason);
            card.setLiked(likedIds.contains(note.getId()));
            card.setBookmarked(bookmarkedIds.contains(note.getId()));
            result.add(card);
        }
        return result;
    }

    public NoteDetailVO toDetailFromDb(Note note, Long viewerId, boolean isAdmin, boolean authorFollowed) {
        User author = userMapper.selectById(note.getAuthorId());
        Channel channel = channelMapper.selectById(note.getChannelId());
        List<String> tags = noteTagMapper.selectTagNamesByNoteIds(List.of(note.getId())).stream()
                .map(NoteTagMapper.NoteTagRow::getTagName)
                .toList();
        List<String> images = noteImageMapper.selectList(
                new LambdaQueryWrapper<NoteImage>()
                        .eq(NoteImage::getNoteId, note.getId())
                        .orderByAsc(NoteImage::getSortOrder, NoteImage::getId)
        ).stream().map(NoteImage::getImageUrl).toList();

        boolean showTakedownReason = NoteStatus.HIDDEN.name().equals(note.getStatus())
                && (isAdmin || (viewerId != null && viewerId.equals(note.getAuthorId())));

        NoteDetailVO vo = new NoteDetailVO();
        fillCardFields(vo, note, author, channel, tags, TimeUtils.now(), showTakedownReason);
        vo.setContent(note.getContent());
        vo.setImages(images);
        vo.setAuthorFollowed(authorFollowed);
        if (viewerId != null) {
            vo.setLiked(!noteLikeMapper.selectLikedNoteIds(viewerId, List.of(note.getId())).isEmpty());
            vo.setBookmarked(!noteBookmarkMapper.selectBookmarkedNoteIds(viewerId, List.of(note.getId())).isEmpty());
        } else {
            vo.setLiked(false);
            vo.setBookmarked(false);
        }
        return vo;
    }

    public void fillCardFields(NoteCardVO card,
                               Note note,
                               User author,
                               Channel channel,
                               List<String> tags,
                               LocalDateTime now,
                               boolean includeTakedownReason) {
        card.setId(note.getId());
        card.setTitle(note.getTitle());
        card.setSpot(note.getSpot());
        card.setCoverUrl(note.getCoverUrl());
        card.setStatus(note.getStatus());
        if (channel != null) {
            ChannelVO chVo = MetaService.toChannelVO(channel);
            card.setChannel(chVo);
            card.setChannelId(channel.getId());
            card.setChannelName(channel.getName());
            card.setChannelCode(channel.getCode());
        } else {
            card.setChannelId(note.getChannelId());
        }
        if (author != null) {
            UserSummaryVO authorVo = AuthService.toSummary(author);
            card.setAuthor(authorVo);
        }
        card.setTags(tags);
        card.setLikeCount(note.getLikeCount());
        card.setBookmarkCount(note.getBookmarkCount());
        card.setCommentCount(note.getCommentCount());
        card.setViewCount(note.getViewCount());
        card.setHotScore(NoteStatus.PUBLISHED.name().equals(note.getStatus())
                ? hotRankingService.computeHotScore(note, now)
                : 0.0);
        if (includeTakedownReason) {
            card.setTakedownReason(note.getTakedownReason());
        }
        card.setPublishedAt(note.getPublishedAt());
        card.setCreatedAt(note.getCreatedAt());
        card.setUpdatedAt(note.getUpdatedAt());
    }
}
