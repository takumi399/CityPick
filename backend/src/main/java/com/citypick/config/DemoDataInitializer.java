package com.citypick.config;

import com.citypick.common.TimeUtils;
import com.citypick.domain.entity.AuditLog;
import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.Comment;
import com.citypick.domain.entity.Note;
import com.citypick.domain.entity.NoteImage;
import com.citypick.domain.entity.NoteTag;
import com.citypick.domain.entity.Tag;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.CommentStatus;
import com.citypick.domain.enums.NoteStatus;
import com.citypick.domain.enums.UserRole;
import com.citypick.domain.enums.UserStatus;
import com.citypick.mapper.AuditLogMapper;
import com.citypick.mapper.ChannelMapper;
import com.citypick.mapper.CommentMapper;
import com.citypick.mapper.NoteBookmarkMapper;
import com.citypick.mapper.NoteImageMapper;
import com.citypick.mapper.NoteLikeMapper;
import com.citypick.mapper.NoteMapper;
import com.citypick.mapper.NoteTagMapper;
import com.citypick.mapper.TagMapper;
import com.citypick.mapper.UserFollowMapper;
import com.citypick.mapper.UserMapper;
import com.citypick.service.FeedInboxService;
import com.citypick.service.FollowService;
import com.citypick.service.HotRankingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "citypick.seed.enabled", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final UserMapper userMapper;
    private final ChannelMapper channelMapper;
    private final NoteMapper noteMapper;
    private final NoteImageMapper noteImageMapper;
    private final TagMapper tagMapper;
    private final NoteTagMapper noteTagMapper;
    private final NoteLikeMapper noteLikeMapper;
    private final NoteBookmarkMapper noteBookmarkMapper;
    private final CommentMapper commentMapper;
    private final UserFollowMapper userFollowMapper;
    private final AuditLogMapper auditLogMapper;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final HotRankingService hotRankingService;
    private final FeedInboxService feedInboxService;
    private final FollowService followService;
    private final String uploadDir;

    public DemoDataInitializer(UserMapper userMapper,
                               ChannelMapper channelMapper,
                               NoteMapper noteMapper,
                               NoteImageMapper noteImageMapper,
                               TagMapper tagMapper,
                               NoteTagMapper noteTagMapper,
                               NoteLikeMapper noteLikeMapper,
                               NoteBookmarkMapper noteBookmarkMapper,
                               CommentMapper commentMapper,
                               UserFollowMapper userFollowMapper,
                               AuditLogMapper auditLogMapper,
                               PasswordEncoder passwordEncoder,
                               TransactionTemplate transactionTemplate,
                               HotRankingService hotRankingService,
                               FeedInboxService feedInboxService,
                               FollowService followService,
                               @Value("${citypick.upload.dir:../.runtime/uploads}") String uploadDir) {
        this.userMapper = userMapper;
        this.channelMapper = channelMapper;
        this.noteMapper = noteMapper;
        this.noteImageMapper = noteImageMapper;
        this.tagMapper = tagMapper;
        this.noteTagMapper = noteTagMapper;
        this.noteLikeMapper = noteLikeMapper;
        this.noteBookmarkMapper = noteBookmarkMapper;
        this.commentMapper = commentMapper;
        this.userFollowMapper = userFollowMapper;
        this.auditLogMapper = auditLogMapper;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = transactionTemplate;
        this.hotRankingService = hotRankingService;
        this.feedInboxService = feedInboxService;
        this.followService = followService;
        this.uploadDir = uploadDir;
    }

    @Override
    public void run(ApplicationArguments args) {
        copySeedImages();

        Long existingUsers = userMapper.selectCount(null);
        if (existingUsers != null && existingUsers > 0) {
            hotRankingService.recomputeHotRanking();
            return;
        }

        List<Long> seededUserIds = transactionTemplate.execute(status -> seedDatabase());
        if (seededUserIds != null && !seededUserIds.isEmpty()) {
            hotRankingService.recomputeHotRanking();
            for (Long uid : seededUserIds) {
                followService.ensureFollowingSetInitialized(uid);
                feedInboxService.rebuildInbox(uid);
            }
            log.info("CityPick demo data initialized: {} users seeded.", seededUserIds.size());
        }
    }

    private void copySeedImages() {
        Path seedDir = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("seed");
        try {
            Files.createDirectories(seedDir);
            for (int i = 1; i <= 16; i++) {
                String filename = String.format("note-%02d.jpg", i);
                Path target = seedDir.resolve(filename);
                if (Files.exists(target)) {
                    continue;
                }
                ClassPathResource resource = new ClassPathResource("seed-images/" + filename);
                if (resource.exists()) {
                    try (InputStream in = resource.getInputStream()) {
                        Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        } catch (IOException ex) {
            log.warn("Failed to copy seed images to {}", seedDir, ex);
        }
    }

    private List<Long> seedDatabase() {
        LocalDateTime now = TimeUtils.now();

        User admin = insertUser("admin", "admin123", "城觅运营官", "社区内容巡检与频道维护", UserRole.ADMIN, now.minusDays(20));
        User linxi = insertUser("linxi", "city1234", "林溪", "偏爱老弄堂咖啡馆和独立书店", UserRole.MEMBER, now.minusDays(18));
        User chengmo = insertUser("chengmo", "city1234", "程默", "周末沿江骑行，顺路扫街拍照", UserRole.MEMBER, now.minusDays(16));
        User susu = insertUser("susu", "city1234", "苏苏", "中古黑胶、胶片和老洋房展览", UserRole.MEMBER, now.minusDays(15));
        User azhe = insertUser("azhe", "city1234", "阿哲", "深夜拉面与街角小酒馆常驻食客", UserRole.MEMBER, now.minusDays(14));
        User yoyo = insertUser("yoyo", "city1234", "Yoyo", "寻找能晒太阳发呆的城市草坪", UserRole.MEMBER, now.minusDays(12));

        List<User> creators = List.of(linxi, chengmo, susu, azhe, yoyo);

        Channel cafe = insertChannel("独立咖啡", "cafe", "巷弄手冲、社区烘焙与安静坐一下午的咖啡馆", 1, now);
        Channel bookstore = insertChannel("静谧书店", "bookstore", "独立选书、艺术画册与阅读角", 2, now);
        Channel park = insertChannel("城市公园", "park", "滨江步道、社区绿地与落日散步路线", 3, now);
        Channel vintage = insertChannel("复古小店", "vintage", "黑胶唱片、器物杂货与中古好物", 4, now);
        Channel exhibition = insertChannel("艺术展陈", "exhibition", "美术馆、小型画廊与周末看展笔记", 5, now);
        Channel food = insertChannel("街角食味", "food", "面馆、小酒馆与深夜暖胃食堂", 6, now);

        Map<String, Tag> tagMap = new LinkedHashMap<>();
        List<SeedSpec> specs = List.of(
                new SeedSpec(linxi, cafe, "永康路转角的阳光手冲，坐窗边很舒服",
                        "点了一杯埃塞水洗手冲，酸度干净带点花香。上午十点半太阳刚斜进木窗，带电脑坐两小时也没人催。",
                        "静安·永康路", "/uploads/seed/note-01.jpg", List.of("日光窗边", "适合办公", "手冲咖啡"),
                        now.minusHours(5), 42, List.of(chengmo, susu, azhe, yoyo), List.of(chengmo, susu)),
                new SeedSpec(chengmo, cafe, "老厂房改建的烘焙间，美式豆子很香",
                        "门口就能闻到烘焙香气，点冰美式配可露丽刚刚好。层高很足，周末下午聊天也不会觉得吵。",
                        "杨浦·大学路", "/uploads/seed/note-02.jpg", List.of("周末去处", "工业风", "手冲咖啡"),
                        now.minusHours(12), 28, List.of(linxi, susu, yoyo), List.of(linxi)),
                new SeedSpec(susu, cafe, "藏在居民楼一楼的社区小店，Dirty一口喝完",
                        "店里只有四张小木桌，老板拉花很稳。点了一杯深烘Dirty，奶感浓厚不腻，路过顺手外带也很方便。",
                        "徐汇·安福路", "/uploads/seed/note-03.jpg", List.of("社区小店", "好喝不踩雷"),
                        now.minusDays(1).minusHours(3), 19, List.of(linxi, azhe), List.of(yoyo)),
                new SeedSpec(linxi, bookstore, "二楼全是建筑和摄影画册的安静书店",
                        "楼梯转上去几乎听不到街上车声，选书偏设计与城市史。点杯热茶可以翻一下午样本书，很解压。",
                        "长宁·愚园路", "/uploads/seed/note-04.jpg", List.of("安静阅读", "艺术画册", "适合独处"),
                        now.minusDays(1).minusHours(8), 35, List.of(chengmo, susu, yoyo), List.of(chengmo, yoyo)),
                new SeedSpec(yoyo, bookstore, "街角旧书店淘到了绝版诗集和老明信片",
                        "木书架排得满满当当，老板会手写每本书的简短推荐卡。翻了半小时找到两本九十年代画册，价格也很友好。",
                        "黄浦·南昌路", "/uploads/seed/note-05.jpg", List.of("旧书淘宝", "安静阅读"),
                        now.minusDays(2).minusHours(2), 21, List.of(linxi, susu), List.of(linxi)),
                new SeedSpec(susu, bookstore, "夜里九点还亮着暖灯的独立阅读空间",
                        "晚上散步路过被橱窗暖灯吸引进去，社科和随笔区做得很扎实。消费一杯气泡水就能坐到十点半打烊。",
                        "静安·陕西北路", "/uploads/seed/note-06.jpg", List.of("夜读去处", "适合独处"),
                        now.minusDays(2).minusHours(9), 15, List.of(chengmo), List.of(linxi, susu)),
                new SeedSpec(chengmo, park, "傍晚五点半的滨江步道，风吹过来太舒服了",
                        "从渡口一路走到芦苇丛那边，江面刚好泛起橘色反光。跑完五公里在长椅上发会儿呆，一天的班味全散了。",
                        "徐汇·西岸滨江", "/uploads/seed/note-07.jpg", List.of("落日散步", "滨江骑行", "免费好去处"),
                        now.minusDays(3).minusHours(1), 54, List.of(linxi, susu, azhe, yoyo), List.of(linxi, yoyo)),
                new SeedSpec(yoyo, park, "大草坪晒太阳野餐，树荫下完全不晒",
                        "铺块野餐垫带了三明治和冰咖啡，旁边有人在遛柯基。下午四点风凉下来，躺着看云很适合放空。",
                        "长宁·中山公园", "/uploads/seed/note-08.jpg", List.of("草坪野餐", "周末去处", "免费好去处"),
                        now.minusDays(3).minusHours(7), 31, List.of(linxi, chengmo, azhe), List.of(susu)),
                new SeedSpec(chengmo, park, "梧桐树影下的口袋公园，清晨人很少",
                        "早上八点买完豆浆走进去，长椅上只有两位看报的老人。阳光穿过树叶斑驳落在地上，随手拍都好看。",
                        "徐汇·衡山路", "/uploads/seed/note-09.jpg", List.of("晨间散步", "梧桐区"),
                        now.minusDays(4).minusHours(2), 18, List.of(linxi, yoyo), List.of()),
                new SeedSpec(susu, vintage, "挑到一张成色很好的City Pop黑胶",
                        "店里按年代和曲风分得非常细，试听机音质也不错。除了黑胶还有些老相机和铜器摆件，够逛四十分钟。",
                        "静安·巨鹿路", "/uploads/seed/note-10.jpg", List.of("黑胶唱片", "中古淘宝", "周末去处"),
                        now.minusDays(4).minusHours(6), 38, List.of(linxi, chengmo, yoyo), List.of(linxi, chengmo)),
                new SeedSpec(azhe, vintage, "满墙手工陶瓷和二手器皿的小杂货铺",
                        "架子上摆满各地搜罗来的茶杯与小花瓶，老板会认真介绍每件器物的窑口。买了两只粗陶咖啡杯，手感很温润。",
                        "长宁·新华路", "/uploads/seed/note-11.jpg", List.of("器物美学", "中古淘宝"),
                        now.minusDays(4).minusHours(10), 22, List.of(susu, yoyo), List.of(susu)),
                new SeedSpec(susu, exhibition, "自然光洒进白墙展厅，光影装置比照片震撼",
                        "周三下午去几乎包场，三楼露台还能俯瞰整片老房子屋顶。展签文字很克制，留出很多自己感受的空间。",
                        "黄浦·外滩源", "/uploads/seed/note-12.jpg", List.of("近期看展", "拍照出片", "建筑空间"),
                        now.minusDays(5).minusHours(2), 47, List.of(linxi, chengmo, azhe, yoyo), List.of(linxi, chengmo, yoyo)),
                new SeedSpec(chengmo, exhibition, "免费预约的社区摄影展，记录了二十年老街变化",
                        "展厅不大但每张照片都很耐看，配了老街坊的语音口述。逛完顺道在院子里坐坐，很值得专程来一趟。",
                        "虹口·多伦路", "/uploads/seed/note-13.jpg", List.of("近期看展", "免费好去处"),
                        now.minusDays(5).minusHours(8), 26, List.of(linxi, susu), List.of(linxi)),
                new SeedSpec(azhe, food, "加班到十点半，这碗豚骨拉面救了命",
                        "汤头熬得浓而不腻，叉烧炙烤过边缘带一点焦香。吧台只有八个座位，一个人安安静静吃面也很自在。",
                        "静安·胶州路", "/uploads/seed/note-14.jpg", List.of("深夜食堂", "一人食", "好喝不踩雷"),
                        now.minusDays(5).minusHours(14), 49, List.of(linxi, chengmo, susu, yoyo), List.of(linxi, susu, yoyo)),
                new SeedSpec(azhe, food, "弄堂口的烧鸟小酒馆，鸡皮烤得脆香",
                        "晚上七点半开始就要等位，推荐紫苏梅子鸡肉串和柚子酒。油烟处理得很好，吃完身上基本没味道。",
                        "徐汇·嘉善路", "/uploads/seed/note-15.jpg", List.of("深夜食堂", "小酒馆", "周末去处"),
                        now.minusDays(6).minusHours(2), 33, List.of(chengmo, susu), List.of(chengmo)),
                new SeedSpec(yoyo, food, "手工贝果刚出炉，抹黑芝麻乳酪绝了",
                        "路过闻到麦香忍不住排队，海盐碱水结和黑芝麻贝果都很扎实。买回家复烤三分钟依然外脆里韧。",
                        "静安·铜仁路", "/uploads/seed/note-16.jpg", List.of("面包甜点", "一人食"),
                        now.minusDays(6).minusHours(6), 27, List.of(linxi, azhe), List.of(linxi, azhe))
        );

        List<Note> publishedNotes = new ArrayList<>();
        for (SeedSpec spec : specs) {
            Note note = insertSeedNote(spec, tagMap);
            publishedNotes.add(note);
        }

        // 2 篇草稿笔记
        insertDraftOrHiddenNote(linxi, cafe, "静安寺附近新开的烘豆小店探访笔记（草稿）",
                "今天路过看到门头刚装修好，下周找个晴天再去拍门口阳光和吧台细节。",
                "静安·愚园东路", "/uploads/seed/note-01.jpg", NoteStatus.DRAFT, null, now.minusHours(4));
        insertDraftOrHiddenNote(azhe, food, "老城厢深夜馄饨摊整理清单（草稿）",
                "已经试过两家，还差老西门那家鲜肉小馄饨，凑齐三家一起发。",
                "黄浦·老西门", "/uploads/seed/note-14.jpg", NoteStatus.DRAFT, null, now.minusHours(9));

        // 1 篇已下架笔记（含下架原因，并写入一条初始审计记录）
        Note hiddenNote = insertDraftOrHiddenNote(susu, vintage, "某中古买手店开业折扣团购推广",
                "加店内微信号报暗号立减五十，前三十名还送帆布袋。",
                "徐汇·乌鲁木齐中路", "/uploads/seed/note-10.jpg", NoteStatus.HIDDEN,
                "包含未授权商业引流联系方式，不符合真实探店记录规范", now.minusDays(1));

        AuditLog audit = new AuditLog();
        audit.setOperatorId(admin.getId());
        audit.setAction("NOTE_TAKEDOWN");
        audit.setTargetType("NOTE");
        audit.setTargetId(hiddenNote.getId());
        audit.setDetail("包含未授权商业引流联系方式，不符合真实探店记录规范");
        audit.setCreatedAt(now.minusHours(20));
        auditLogMapper.insert(audit);

        // 两级评论样例
        if (publishedNotes.size() >= 3) {
            Note n0 = publishedNotes.get(0);
            Comment c1 = insertComment(n0.getId(), chengmo.getId(), null, null,
                    "上午十点半那束斜射光真的很绝，我也最喜欢靠窗第二张桌子。", now.minusHours(4));
            insertComment(n0.getId(), linxi.getId(), c1.getId(), chengmo.getId(),
                    "对的，十一点前人也不多，插座就在桌腿边上。", now.minusHours(3));
            insertComment(n0.getId(), susu.getId(), null, null,
                    "请问他家有非咖啡饮品吗？想带不喝咖啡的朋友一起去。", now.minusHours(2));
            noteMapper.recomputeCommentCount(n0.getId());

            Note n6 = publishedNotes.get(6);
            Comment c2 = insertComment(n6.getId(), linxi.getId(), null, null,
                    "西岸这段傍晚跑步太舒服了，风大记得带件防风外套。", now.minusDays(2));
            insertComment(n6.getId(), chengmo.getId(), c2.getId(), linxi.getId(),
                    "是的，五点半以后江风凉得挺快。", now.minusDays(1));
            noteMapper.recomputeCommentCount(n6.getId());

            Note n13 = publishedNotes.get(13);
            insertComment(n13.getId(), yoyo.getId(), null, null,
                    "每次加班路过都吃一碗，溏心蛋火候刚好。", now.minusDays(3));
            noteMapper.recomputeCommentCount(n13.getId());
        }

        // 关注关系（包含共同关注，方便演示共同关注 SINTER 与关注流）
        addFollow(linxi, chengmo, now.minusDays(10));
        addFollow(linxi, susu, now.minusDays(9));
        addFollow(linxi, azhe, now.minusDays(8));

        addFollow(chengmo, linxi, now.minusDays(10));
        addFollow(chengmo, susu, now.minusDays(7));
        addFollow(chengmo, yoyo, now.minusDays(6));

        addFollow(susu, linxi, now.minusDays(8));
        addFollow(susu, chengmo, now.minusDays(7));

        addFollow(azhe, linxi, now.minusDays(6));
        addFollow(azhe, yoyo, now.minusDays(5));

        addFollow(yoyo, linxi, now.minusDays(5));
        addFollow(yoyo, chengmo, now.minusDays(4));
        addFollow(yoyo, susu, now.minusDays(3));

        List<Long> ids = new ArrayList<>();
        ids.add(admin.getId());
        for (User u : creators) {
            ids.add(u.getId());
        }
        return ids;
    }

    private User insertUser(String username,
                            String rawPassword,
                            String nickname,
                            String bio,
                            UserRole role,
                            LocalDateTime createdAt) {
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setNickname(nickname);
        u.setBio(bio);
        u.setRole(role.name());
        u.setStatus(UserStatus.ACTIVE.name());
        u.setCreatedAt(createdAt);
        u.setUpdatedAt(createdAt);
        userMapper.insert(u);
        return u;
    }

    private Channel insertChannel(String name, String code, String desc, int sortOrder, LocalDateTime now) {
        Channel c = new Channel();
        c.setName(name);
        c.setCode(code);
        c.setDescription(desc);
        c.setSortOrder(sortOrder);
        c.setEnabled(true);
        c.setCreatedAt(now);
        c.setUpdatedAt(now);
        channelMapper.insert(c);
        return c;
    }

    private Note insertSeedNote(SeedSpec spec, Map<String, Tag> tagMap) {
        Note n = new Note();
        n.setAuthorId(spec.author.getId());
        n.setChannelId(spec.channel.getId());
        n.setTitle(spec.title);
        n.setContent(spec.content);
        n.setSpot(spec.spot);
        n.setCoverUrl(spec.coverUrl);
        n.setStatus(NoteStatus.PUBLISHED.name());
        n.setLikeCount(spec.likedBy.size());
        n.setBookmarkCount(spec.bookmarkedBy.size());
        n.setCommentCount(0);
        n.setViewCount(spec.views);
        n.setPublishedAt(spec.publishedAt);
        n.setCreatedAt(spec.publishedAt.minusMinutes(10));
        n.setUpdatedAt(spec.publishedAt);
        noteMapper.insert(n);

        NoteImage img = new NoteImage();
        img.setNoteId(n.getId());
        img.setImageUrl(spec.coverUrl);
        img.setSortOrder(0);
        noteImageMapper.insert(img);

        for (String tagName : spec.tags) {
            Tag tag = tagMap.get(tagName);
            if (tag == null) {
                tag = new Tag();
                tag.setName(tagName);
                tag.setUseCount(1);
                tagMapper.insert(tag);
                tagMap.put(tagName, tag);
            } else {
                tag.setUseCount(tag.getUseCount() + 1);
                tagMapper.incrementUseCount(tag.getId(), 1);
            }
            NoteTag nt = new NoteTag();
            nt.setNoteId(n.getId());
            nt.setTagId(tag.getId());
            noteTagMapper.insert(nt);
        }

        for (User u : spec.likedBy) {
            noteLikeMapper.insertIgnore(n.getId(), u.getId(), spec.publishedAt.plusMinutes(15));
        }
        for (User u : spec.bookmarkedBy) {
            noteBookmarkMapper.insertIgnore(n.getId(), u.getId(), spec.publishedAt.plusMinutes(20));
        }
        return n;
    }

    private Note insertDraftOrHiddenNote(User author,
                                         Channel channel,
                                         String title,
                                         String content,
                                         String spot,
                                         String coverUrl,
                                         NoteStatus status,
                                         String takedownReason,
                                         LocalDateTime time) {
        Note n = new Note();
        n.setAuthorId(author.getId());
        n.setChannelId(channel.getId());
        n.setTitle(title);
        n.setContent(content);
        n.setSpot(spot);
        n.setCoverUrl(coverUrl);
        n.setStatus(status.name());
        n.setTakedownReason(takedownReason);
        n.setLikeCount(0);
        n.setBookmarkCount(0);
        n.setCommentCount(0);
        n.setViewCount(0);
        n.setPublishedAt(status == NoteStatus.HIDDEN ? time.minusHours(2) : null);
        n.setCreatedAt(time.minusHours(3));
        n.setUpdatedAt(time);
        noteMapper.insert(n);

        NoteImage img = new NoteImage();
        img.setNoteId(n.getId());
        img.setImageUrl(coverUrl);
        img.setSortOrder(0);
        noteImageMapper.insert(img);
        return n;
    }

    private Comment insertComment(Long noteId,
                                  Long userId,
                                  Long rootId,
                                  Long replyToUserId,
                                  String content,
                                  LocalDateTime createdAt) {
        Comment c = new Comment();
        c.setNoteId(noteId);
        c.setUserId(userId);
        c.setRootId(rootId);
        c.setReplyToUserId(replyToUserId);
        c.setContent(content);
        c.setStatus(CommentStatus.ACTIVE.name());
        c.setCreatedAt(createdAt);
        commentMapper.insert(c);
        return c;
    }

    private void addFollow(User follower, User followee, LocalDateTime createdAt) {
        userFollowMapper.insertIgnore(follower.getId(), followee.getId(), createdAt);
    }

    private record SeedSpec(
            User author,
            Channel channel,
            String title,
            String content,
            String spot,
            String coverUrl,
            List<String> tags,
            LocalDateTime publishedAt,
            int views,
            List<User> likedBy,
            List<User> bookmarkedBy
    ) {}
}
