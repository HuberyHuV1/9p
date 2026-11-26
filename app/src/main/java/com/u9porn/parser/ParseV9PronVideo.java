package com.u9porn.parser;

import android.text.TextUtils;
import android.util.Base64;

import com.orhanobut.logger.Logger;
import com.u9porn.data.db.entity.V9PornItem;
import com.u9porn.data.db.entity.VideoResult;
import com.u9porn.data.model.BaseResult;
import com.u9porn.data.model.User;
import com.u9porn.data.model.VideoComment;
import com.u9porn.exception.MessageException;
import com.u9porn.utils.StringUtils;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author flymegoc
 * @date 2017/11/15
 * @fix tech on 2020/04/12
 * @describe
 */

public class ParseV9PronVideo {

    private static final String TAG = ParseV9PronVideo.class.getSimpleName();

    /**
     * 解析主页
     *
     * @param html 主页html
     * @return 视频列表
     */
    public static List<V9PornItem> parseIndex(String html) {

        Document doc = Jsoup.parse(html);

        Element body = doc.getElementById("wrapper");
        Element container = body == null ? null : body.selectFirst("div.container");
        return parserByDivContainer(container);

    }


    /**
     * 解析其他类别
     *
     * @param html 类别
     * @return 列表
     */
    public static BaseResult<List<V9PornItem>> parseByCategory(String html) {

        Document doc = Jsoup.parse(html);

        Element body = doc.getElementById("wrapper");
        Element container = body == null ? null : body.selectFirst("div.container");
        List<V9PornItem> v9PornItemList = parserByDivContainer(container);


        // get page info
        int totalPage = 1;
        Element paging = body == null ? null : body.getElementById("paging");
        if (paging != null) {
            Elements a = paging.select("a");
            if (a.size() > 2) {
                String ppp = a.get(a.size() - 2).text();
                if (TextUtils.isDigitsOnly(ppp)) {
                    totalPage = Integer.parseInt(ppp);
                }
            }
        }

        /*
        int totalPage = 1;
        List<V9PornItem> v9PornItemList = new ArrayList<>();
        Document doc = Jsoup.parse(html);
        Element body = doc.getElementById("fullside");

        Elements listchannel = body.getElementsByClass("listchannel");
        for (Element element : listchannel) {
            V9PornItem v9PornItem = new V9PornItem();
            String contentUrl = element.select("a").first().attr("href");
            //Logger.d(contentUrl);
            contentUrl = contentUrl.substring(0, contentUrl.indexOf("&"));
            // Logger.d(contentUrl);
            String viewKey = contentUrl.substring(contentUrl.indexOf("=") + 1);
            v9PornItem.setViewKey(viewKey);

            String imgUrl = element.select("a").first().select("img").first().attr("src");
            //  Logger.d(imgUrl);
            v9PornItem.setImgUrl(imgUrl);

            String title = element.select("a").first().select("img").first().attr("title");
            //  Logger.d(title);
            v9PornItem.setTitle(title);


            String allInfo = element.text();

            int sindex = allInfo.indexOf("时长");

            String duration = allInfo.substring(sindex + 3, sindex + 8);
            v9PornItem.setDuration(duration);

            int start = allInfo.indexOf("添加时间");
            String info = allInfo.substring(start);
            v9PornItem.setInfo(info.replace("还未被评分", ""));
            //  Logger.d(info);

            v9PornItemList.add(v9PornItem);
        }
        //总页数
        Element pagingnav = body.getElementById("paging");
        Elements a = pagingnav.select("a");
        if (a.size() > 2) {
            String ppp = a.get(a.size() - 2).text();
            if (TextUtils.isDigitsOnly(ppp)) {
                totalPage = Integer.parseInt(ppp);
                //    Logger.d("总页数：" + totalPage);
            }
        }
        */

        BaseResult<List<V9PornItem>> baseResult = new BaseResult<>();
        baseResult.setTotalPage(totalPage);
        baseResult.setData(v9PornItemList);
        return baseResult;
    }


    private static List<V9PornItem> parserByDivContainer(Element container) {
        List<V9PornItem> v9PornItemList = new ArrayList<>();
        if (container == null) {
            return v9PornItemList;
        }
        Elements select = container.select("div.row>div.col-sm-12>div.row>div");

        for (Element item : select) {
            Element a = item.selectFirst("a");
            if (a == null) {
                continue;
            }
            String title = readVideoTitle(a);
            if (TextUtils.isEmpty(title)) {
                continue;
            }
            V9PornItem v9PornItem = new V9PornItem();
            v9PornItem.setTitle(title);

            Element imgEle = a.selectFirst("img.img-responsive");
            if (imgEle != null) {
                v9PornItem.setImgUrl(imgEle.attr("src"));
            }

            Element durationEle = a.selectFirst("span.duration");
            if (durationEle != null) {
                v9PornItem.setDuration(durationEle.text().trim());
            } else {
                v9PornItem.setDuration("00:00");
            }


            String contentUrl = a.attr("href");

            int queryIndex = contentUrl.indexOf("?");
            String viewKey = queryIndex >= 0 ? contentUrl.substring(queryIndex + 1) : contentUrl;
            v9PornItem.setViewKey(viewKey);

            String allInfo = item.text();

            int start = indexOfAny(allInfo, "添加时间:", "添加時間:", "Added:", "热度:");
            String info = start >= 0 ? allInfo.substring(start) : "";
            try {
                if (TextUtils.equals(v9PornItem.getDuration(), "00:00")) {
                    String duration = allInfo.substring(allInfo.indexOf("时长:") + 3, allInfo.indexOf("查看"));
                    v9PornItem.setDuration(duration);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            v9PornItem.setInfo(info);
            // Logger.d(info);
            v9PornItemList.add(v9PornItem);

        }


        return v9PornItemList;
    }

    private static String readVideoTitle(Element anchor) {
        Element titleEle = anchor.getElementsByClass("video-title").first();
        if (titleEle != null) {
            return titleEle.text().trim();
        }
        Element bdi = anchor.selectFirst("bdi");
        if (bdi != null) {
            return bdi.text().trim();
        }
        return "";
    }

    private static int indexOfAny(String text, String... markers) {
        for (String marker : markers) {
            int index = text.indexOf(marker);
            if (index >= 0) {
                return index;
            }
        }
        return -1;
    }


    public static BaseResult<List<V9PornItem>> parseSearchVideos(String html) {
        int totalPage = 1;
        List<V9PornItem> v9PornItemList = new ArrayList<>();
        Document doc = Jsoup.parse(html);
        Element body = doc.getElementById("fullside");
        if (body == null) {
            String errorMsg = parseErrorInfo(html);
            Logger.t(TAG).d(errorMsg);
            BaseResult<List<V9PornItem>> baseResult = new BaseResult<>();

            baseResult.setCode(BaseResult.ERROR_CODE);
            baseResult.setMessage(errorMsg);
            return baseResult;
        }
        Elements listchannel = body.getElementsByClass("listchannel");
        for (Element element : listchannel) {
            V9PornItem v9PornItem = new V9PornItem();
            String contentUrl = element.select("a").first().attr("href");
            //Logger.d(contentUrl);
            contentUrl = contentUrl.substring(0, contentUrl.indexOf("&"));
            //Logger.d(contentUrl);

            String viewKey = contentUrl.substring(contentUrl.indexOf("=") + 1);
            v9PornItem.setViewKey(viewKey);
            //Logger.d(viewKey);

            String imgUrl = element.select("a").first().select("img").first().attr("src");
            //Logger.d(imgUrl);
            v9PornItem.setImgUrl(imgUrl);

            String title = element.select("span.title").text();
            //Logger.d(title);
            v9PornItem.setTitle(title);

            String duration = element.select("span.duration").text();
            v9PornItem.setDuration(duration);

            String allInfo = element.text();

            int start = allInfo.indexOf("添加时间");
            String info = allInfo.substring(start);
            v9PornItem.setInfo(info.replace("还未被评分", ""));
            //Logger.d(info);

            v9PornItemList.add(v9PornItem);
        }
        //总页数
        Element pagingnav = body.getElementById("paging");
        Elements a = pagingnav.select("a");
        if (a.size() > 2) {
            String ppp = a.get(a.size() - 2).text();
            if (TextUtils.isDigitsOnly(ppp)) {
                totalPage = Integer.parseInt(ppp);
                //Logger.d("总页数：" + totalPage);
            }
        }
        BaseResult<List<V9PornItem>> baseResult = new BaseResult<>();
        baseResult.setTotalPage(totalPage);
        baseResult.setData(v9PornItemList);
        return baseResult;
    }

    /**
     * 解析视频播放连接
     *
     * @param html 视频页
     * @return 视频连接
     */
    public static VideoResult parseVideoPlayUrl(String html, User user) throws MessageException {
        VideoResult videoResult = new VideoResult();
        if (html.contains("你每天只可观看10个视频")) {
            Logger.d("已经超出观看上限了");
            //设置标志位,用于上传日志
            videoResult.setId(VideoResult.OUT_OF_WATCH_TIMES);
            return videoResult;
        }

        Document doc = Jsoup.parse(html);


        // 先直接取 source。当前页面把直链包在 HTML 注释里，jsoup 取不到，会落到后面的解密。
        String videoUrl = null;
        try {
            Element video = doc.select("video").first();
            if (video != null) {
                Element source = video.select("source").first();
                if (source != null) {
                    videoUrl = source.attr("src");
                }
            }
        } catch (Exception e) {
            Logger.t(TAG).e("解析source失败，尝试获取加密链接");
        }
        try {
            if (TextUtils.isEmpty(videoUrl)) {
                videoUrl = decodeVideoUrl(html);
            }
        } catch (Exception e) {
            Logger.t(TAG).e("解析加密链接失败");
        }

        if (TextUtils.isEmpty(videoUrl)) {
            if (html.contains("找不到页面") || html.contains("can not found")) {
                throw new MessageException("视频页面不存在，请换一个地址后再试");
            }
            if (isMemberOnlyPage(html)) {
                throw new MessageException("最新视频仅限登录用户观看，游客只能观看 3 天前的视频");
            }
            throw new MessageException("无法解析视频地址");
        }

        videoResult.setVideoUrl(videoUrl);
        Logger.t(TAG).d("视频链接：" + videoUrl);

        videoResult.setVideoId(extractVideoId(videoUrl));
        Logger.t(TAG).d("视频Id：" + videoResult.getVideoId());

        Element ownerLink = doc.select("a[href*=UID]").first();
        if (ownerLink != null) {
            String ownerUrl = ownerLink.attr("href");
            int eq = ownerUrl.indexOf("=");
            if (eq >= 0 && eq < ownerUrl.length() - 1) {
                videoResult.setOwnerId(ownerUrl.substring(eq + 1));
            }
            videoResult.setOwnerName(ownerLink.text());
            Logger.t(TAG).d("作者Id：" + videoResult.getOwnerId());
            Logger.t(TAG).d("作者：" + videoResult.getOwnerName());
        }

        Element favorite = doc.getElementById("favorite");
        if (favorite != null) {
            Element uidElement = favorite.getElementById("UID");
            Element vidElement = favorite.getElementById("VID");
            Element vuidElement = favorite.getElementById("VUID");
            String uid = uidElement == null ? "" : uidElement.text();
            String vuid = vuidElement == null ? "" : vuidElement.text();
            Logger.t(TAG).d("userId:::" + uid);
            if (TextUtils.isEmpty(uid)) {
                uid = "0";
            }
            try {
                user.setUserId(Integer.parseInt(uid));
            } catch (NumberFormatException ignored) {
                user.setUserId(0);
            }
            Logger.t(TAG).d("authorId:::" + vuid);
            videoResult.setAuthorId(vuid);
            if (vidElement != null) {
                Logger.t(TAG).d("vid:::" + vidElement.text());
            }
        }

        Element player = doc.getElementById("player_one");
        if (player != null) {
            String thumImg = player.attr("poster");
            videoResult.setThumbImgUrl(thumImg);
            Logger.t(TAG).d("缩略图：" + thumImg);
        }

        Elements elementsByClass = doc.getElementsByClass("videodetails-yakov");


        for (Element element : elementsByClass) {

            Element header = element.selectFirst("h4.login_register_header");
            if (header == null) {
                continue;
            }
            String h4Header = header.text().trim();
            if (h4Header.contains("视频信息") || h4Header.contains("Video Information")) {
                String allInfo = element.text();

                int addTime = allInfo.indexOf("添加时间");
                int author = allInfo.indexOf("作者");
                String addDate = "";
                if (addTime != -1 && author != -1) {
                    addDate = allInfo.substring(addTime, author);
                }
                videoResult.setAddDate(addDate);
                Logger.t(TAG).d("添加时间：" + addDate);

                int regIndex = allInfo.indexOf("注册");
                int introduction = allInfo.indexOf("简介");
                String otherInfo = "";
                if (regIndex != -1 && introduction != -1) {
                    otherInfo = allInfo.substring(regIndex, introduction);
                }
                videoResult.setUserOtherInfo(otherInfo);
                Logger.t(TAG).d(otherInfo);
            } else if (h4Header.contains("留言") || h4Header.toLowerCase().contains("comment")) {
            } else {
                videoResult.setVideoName(h4Header);
                Logger.t(TAG).d("视频标题：" + h4Header);
            }
        }
        return videoResult;
    }

    private static boolean isMemberOnlyPage(String html) {
        return html.contains("最新视频仅限登录用户观看")
                || html.contains("logged-in members only")
                || html.contains("older than 3 days")
                || html.contains("游客可以观看")
                || html.contains("游客只能");
    }

    private static String extractVideoId(String videoUrl) {
        int endIndex = videoUrl.indexOf(".mp4");
        if (endIndex > 0) {
            int startIndex = videoUrl.substring(0, endIndex).lastIndexOf("/");
            return videoUrl.substring(startIndex + 1, endIndex);
        }
        int slash = videoUrl.lastIndexOf("/");
        String videoId = slash >= 0 ? videoUrl.substring(slash + 1) : videoUrl;
        int query = videoId.indexOf("?");
        if (query >= 0) {
            videoId = videoId.substring(0, query);
        }
        return videoId;
    }

    private static String decodeVideoUrl(String html) {

        // 页面把直链做成 strencode2("%3c%73%6f%75%72%63%65...")。
        // 旧页面是 document.write(strencode2("..."))，现在是 var vbF0=strencode2("...")。
        Matcher encoded = Pattern.compile("strencode2\\(\"([^\"]+)\"\\)").matcher(html);
        if (encoded.find()) {
            try {
                String decoded = URLDecoder.decode(encoded.group(1).replace("+", "%2B"), "UTF-8");
                Element source = Jsoup.parse(decoded).select("source").first();
                if (source != null && !TextUtils.isEmpty(source.attr("src"))) {
                    return source.attr("src");
                }
            } catch (UnsupportedEncodingException ignored) {
            }
        }

        // 找不到的话 解密
        final String reg = "document.write\\(strencode\\(\"(.+)\",\"(.+)\",\"(.+)\"+\\)\\);";
//        final String reg = "document.write\\(strencode\\(\"(.+)\",\"(.+)\",.+\\)\\);";
        Pattern p = Pattern.compile(reg);
        Matcher m = p.matcher(html);
        String param1 = "", param2 = "",param3 = "";

        if (m.find()) {
            param1 = m.group(1);
            param2 = m.group(2);
            param3 = m.group(3);
            if(param3.substring(param3.length()-1).equals("2")){
                String tmp=param1;
                param1=param2;
                param2=tmp;
            }
            param1 = new String(Base64.decode(param1.getBytes(), Base64.DEFAULT));
            String source_str = "";
            for (int i = 0, k = 0; i < param1.length(); i++) {
                k = i % param2.length();
                source_str += "" + (char) (param1.codePointAt(i) ^ param2.codePointAt(k));
            }
            Logger.t(TAG).d("视频source1：" + source_str);
            source_str = new String(Base64.decode(source_str.getBytes(), Base64.DEFAULT));
            Logger.t(TAG).d("视频source2：" + source_str);
            Document source = Jsoup.parse(source_str);
            return source.select("source").first().attr("src");
        }
        return "";
    }

    /**
     * 解析登录用户信息
     *
     * @return 用户
     */
    public static User parseUserInfo(String html) {
        User user = new User();
        Document doc = Jsoup.parse(html);
        //新帐号注册成功登录后信息不一样，导致无法解析
        Element element = doc.getElementById("userinfo-title");
        if (element == null) {
            user.setLogin(true);
            user.setUserName("无法解析用户信息...");
            return user;
        }

        //解析用户uid，2018年3月29日 似乎已经失效了,可在播放界面获取
        Element userLickElement = element.select("a").first();
        if (userLickElement != null) {
            String userLinks = userLickElement.attr("href");
            int uid = Integer.parseInt(StringUtils.subString(userLinks, userLinks.indexOf("=") + 1, userLinks.length()));
            user.setUserId(uid);
            Logger.t(TAG).d(userLinks);
            Logger.t(TAG).d(uid);
        } else {
            Logger.t(TAG).d("无法解析用户uid");
        }
        String userInfoTitle = doc.getElementById("userinfo-title").text();
        String userName = StringUtils.subString(userInfoTitle, userInfoTitle.indexOf("欢迎") + 3, userInfoTitle.indexOf("用户状态"));
        Logger.t(TAG).d(userName);
        user.setUserName(userName);

        String userAccountStatus = doc.getElementById("userinfo-title").select("font").first().text();
        Logger.t(TAG).d(userAccountStatus);
        user.setStatus(userAccountStatus);

        String userContent = doc.getElementById("userinfo-content").text();
        Logger.t(TAG).d(userContent);

        String lastLoginTime = userContent.substring(userContent.indexOf("最后登录"), userContent.indexOf("IP:"));
        String lastLoginIP = userContent.substring(userContent.indexOf("IP:"), userContent.indexOf("点此查看"));
        user.setLastLoginTime(lastLoginTime);
        user.setLastLoginIP(lastLoginIP);

        Logger.t(TAG).d(lastLoginTime);
        Logger.t(TAG).d(lastLoginIP);

        return user;
    }

    /**
     * 解析我的收藏
     *
     * @param html html
     * @return list
     */
    public static BaseResult<List<V9PornItem>> parseMyFavorite(String html) {
        Document doc = Jsoup.parse(html);
        Element body = doc.getElementById("wrapper");

        Element container = body.selectFirst("div.container");

        List<V9PornItem> v9PornItemList = new ArrayList<>();
        Elements select = container.select("div.row>div.col-sm-12>div.row>div");
        for (Element item : select) {
            Element a = item.selectFirst("a");
            if (a == null) {
                continue;
            }
            String title = readVideoTitle(a);
            if (TextUtils.isEmpty(title)) {
                continue;
            }
            V9PornItem v9PornItem = new V9PornItem();
            v9PornItem.setTitle(title);

            Element imgEle = a.selectFirst("img.img-responsive");
            if (imgEle != null) {
                v9PornItem.setImgUrl(imgEle.attr("src"));
            }

            Element durationEle = a.selectFirst("span.duration");
            if (durationEle != null) {
                v9PornItem.setDuration(durationEle.text().trim());
            } else {
                v9PornItem.setDuration("00:00");
            }


            String contentUrl = a.attr("href");

            int queryIndex = contentUrl.indexOf("?");
            String viewKey = queryIndex >= 0 ? contentUrl.substring(queryIndex + 1) : contentUrl;
            v9PornItem.setViewKey(viewKey);

            String allInfo = item.text();

            int start = indexOfAny(allInfo, "添加时间:", "添加時間:", "Added:", "热度:");
            String info = start >= 0 ? allInfo.substring(start) : "";
            try {
                if (TextUtils.equals(v9PornItem.getDuration(), "00:00")) {
                    String duration = allInfo.substring(allInfo.indexOf("时长:") + 3, allInfo.indexOf("查看"));
                    v9PornItem.setDuration(duration);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            v9PornItem.setInfo(info);
            // Logger.d(info);
            String rvid = item.select("input").first().attr("value");
            Logger.t(TAG).d("rvid::" + rvid);
            VideoResult videoResult = new VideoResult();
            videoResult.setId(VideoResult.OUT_OF_WATCH_TIMES);
            videoResult.setVideoId(rvid);
            v9PornItem.setVideoResult(videoResult);
            v9PornItemList.add(v9PornItem);

        }
        // get page info
        int totalPage = 1;
        Element paging = body.getElementById("paging");
        Elements a = paging.select("a");
        if (a.size() > 2) {
            String ppp = a.get(a.size() - 2).text();
            if (TextUtils.isDigitsOnly(ppp)) {
                totalPage = Integer.parseInt(ppp);
                //Logger.d("总页数：" + totalPage);
            }
        }

        BaseResult<List<V9PornItem>> baseResult = new BaseResult<>();
        //尝试解析删除信息
        Elements msgElements = doc.select("div.msgbox");
        if (msgElements != null) {
            String msgInfo = msgElements.text();
            if (!TextUtils.isEmpty(msgInfo)) {
                baseResult.setCode(BaseResult.SUCCESS_CODE);
                baseResult.setMessage(msgInfo);
            }
        } else {
            String errorMsg = parseErrorInfo(html);
            if (!TextUtils.isEmpty(errorMsg)) {
                baseResult.setMessage(errorMsg);
                baseResult.setCode(BaseResult.ERROR_CODE);
            }
        }

        baseResult.setTotalPage(totalPage);
        baseResult.setData(v9PornItemList);

        return baseResult;
    }

    /**
     * 解析作者更多视频
     *
     * @param html html
     * @return list
     */
    public static BaseResult<List<V9PornItem>> parseAuthorVideos(String html) {
        int totalPage = 1;

        Document doc = Jsoup.parse(html);


        Element body = doc.getElementById("wrapper");

        Element container = body.selectFirst("div.container");
        List<V9PornItem> v9PornItemList = parserByDivContainer(container);


        //总页数
        Element pagingnav = doc.getElementById("paging");
        if (pagingnav != null) {
            Elements a = pagingnav.select("a");
            if (a.size() >= 2) {
                String ppp = a.get(a.size() - 2).text();
                if (TextUtils.isDigitsOnly(ppp)) {
                    totalPage = Integer.parseInt(ppp);
                    //Logger.d("总页数：" + totalPage);
                }
            }
        }

        BaseResult<List<V9PornItem>> baseResult = new BaseResult<>();
        baseResult.setTotalPage(totalPage);
        baseResult.setData(v9PornItemList);

        return baseResult;
    }

    /**
     * 解析错误提示
     *
     * @param html html
     * @return 错误洗洗脑
     */
    public static String parseErrorInfo(String html) {
        String errorInfo = "";
        Document doc = Jsoup.parse(html);
        Elements errorElements = doc.select("div.errorbox");
        if (errorElements != null) {
            errorInfo = errorElements.text();
        }
        return errorInfo;
    }

    /**
     * 解析视频评论
     *
     * @param html 评论html
     * @return 评论列表
     */
    public static List<VideoComment> parseVideoComment(String html) {
        List<VideoComment> videoCommentList = new ArrayList<>();
        Document doc = Jsoup.parse(html);
        Elements elements = doc.select("table.comment-divider");
        for (Element element : elements) {
            VideoComment videoComment = new VideoComment();

            String ownnerUrl = element.select("a[href*=UID]").first().attr("href");
            String uid = ownnerUrl.substring(ownnerUrl.indexOf("=") + 1, ownnerUrl.length());
            videoComment.setUid(uid);
            //Logger.t(TAG).d(uid);

            String uName = element.select("a[href*=UID]").first().text();
            videoComment.setuName(uName);
            Logger.t(TAG).d(uName);

            String replyTime = element.select("span.comment-info").first().text();
            videoComment.setReplyTime(replyTime.replace("(", "").replace(")", ""));
            // Logger.t(TAG).d(replyTime);

            String tmpreplyId = element.select("div.comment-body").first().attr("id");
            String replyId = tmpreplyId.substring(tmpreplyId.lastIndexOf("_") + 1, tmpreplyId.length());
            videoComment.setReplyId(replyId);
            // Logger.t(TAG).d("replyId:" + replyId);

            String comment = element.select("div.comment-body").first().text().replace("举报", "").replace("Show", "");
            //            videoComment.setContentMessage(comment.replace("Show", ""));
            //Logger.t(TAG).d(comment);

            List<String> tmpQuoteList = new ArrayList<>();
            tmpQuoteList.add(comment);
            Elements quotes = element.select("div.comment-body").select("div.comment_quote");
            for (Element element1 : quotes) {
                String quote = element1.text();
                tmpQuoteList.add(quote);
            }

            List<String> quoteList = new ArrayList<>();
            for (int i = 0; i < tmpQuoteList.size(); i++) {
                String quote;
                if (i + 1 >= tmpQuoteList.size()) {
                    quote = tmpQuoteList.get(i);
                    quoteList.add(0, quote.trim());
                    //Logger.t(TAG).d(quote);
                    break;
                }
                quote = tmpQuoteList.get(i).replace(tmpQuoteList.get(i + 1), "");
                quoteList.add(0, quote.trim());
                //Logger.t(TAG).d(quote);
            }

            videoComment.setCommentQuoteList(quoteList);

            String info = element.select("td").first().text();
            String titleInfo = info.substring(0, info.indexOf("("));
            videoComment.setTitleInfo(titleInfo.replace(uName, ""));
            // Logger.t(TAG).d(titleInfo);

            videoCommentList.add(videoComment);
        }
        return videoCommentList;
    }
}
