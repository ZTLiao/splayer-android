import json, urllib.parse, urllib.request, sys

BASE = "https://neteasecloudmusicapi-main-api.vercel.app"
UA = {"User-Agent": "Mozilla/5.0 (Linux; Android 14; Pixel 8)", "Referer": "https://music.163.com/"}

ENDPOINTS = [
 ("search/hot/detail", {}),
 ("search/suggest", {"keywords": "周杰伦", "type": "mobile"}),
 ("search/multimatch", {"keywords": "晴天"}),
 ("search/default", {}),
 ("cloudsearch", {"keywords": "晴天", "limit": "5", "offset": "0", "type": "1"}),
 ("album", {"id": "32311"}),
 ("album/detail/dynamic", {"id": "32311"}),
 ("album/sub", {"id": "32311", "t": "1"}),
 ("artist/list", {"type": "-1", "area": "-1", "initial": "-1", "limit": "5"}),
 ("artist/detail", {"id": "6452"}),
 ("artists", {"id": "6452"}),
 ("artist/songs", {"id": "6452", "limit": "5", "offset": "0", "order": "hot"}),
 ("artist/album", {"id": "6452", "limit": "5"}),
 ("artist/mv", {"id": "6452", "limit": "5"}),
 ("artist/sub", {"id": "6452", "t": "1"}),
 ("ugc/artist/search", {"keyword": "周杰伦", "limit": "3"}),
 ("song/detail", {"ids": "347230"}),
 ("song/music/detail", {"id": "347230"}),
 ("song/url/v1", {"id": "347230", "level": "exhigh"}),
 ("song/url", {"id": "347230", "br": "999000", "immerseType": "c51"}),
 ("song/download/url/v1", {"id": "347230", "level": "exhigh"}),
 ("lyric/new", {"id": "347230"}),
 ("like", {"id": "347230", "like": "true"}),
 ("search/match", {"title": "晴天", "artist": "周杰伦", "album": "叶惠美", "duration": "269", "md5": ""}),
 ("song/dynamic/cover", {"id": "347230"}),
 ("song/chorus", {"id": "347230"}),
 ("song/wiki/summary", {"id": "347230"}),
 ("sheet/list", {"id": "347230"}),
 ("sheet/preview", {"id": "347230"}),
 ("music/first/listen/info", {"id": "347230"}),
 ("recommend/songs", {}),
 ("recommend/songs/dislike", {"id": "347230"}),
 ("recommend/resource", {}),
 ("personalized", {"limit": "5"}),
 ("personalized/newsong", {"limit": "5"}),
 ("personalized/mv", {"limit": "5"}),
 ("personalized/djprogram", {"limit": "5"}),
 ("personalized/privatecontent", {"limit": "5"}),
 ("top/artists", {"limit": "5"}),
 ("top/song", {"type": "0"}),
 ("album/new", {"cat": "ALL", "limit": "5"}),
 ("personal_fm", {}),
 ("fm_trash", {"id": "347230"}),
 ("playlist/detail", {"id": "3778678"}),
 ("playlist/track/all", {"id": "3778678", "limit": "5"}),
 ("playmode/intelligence/list", {"id": "347230", "pid": "3778678"}),
 ("playlist/catlist", {}),
 ("playlist/highquality/tags", {}),
 ("top/playlist", {"cat": "全部", "limit": "5"}),
 ("top/playlist/highquality", {"cat": "全部", "limit": "5"}),
 ("toplist/detail", {}),
 ("user/account", {}),
 ("user/detail", {"uid": "1"}),
 ("user/level", {}),
 ("user/subcount", {}),
 ("user/playlist", {"uid": "1", "limit": "5"}),
 ("album/sublist", {"limit": "5"}),
 ("artist/sublist", {"limit": "5"}),
 ("mv/sublist", {"limit": "5"}),
 ("dj/sublist", {"limit": "5"}),
 ("likelist", {"uid": "1"}),
 ("scrobble", {"id": "347230"}),
 ("daily_signin", {"type": "0"}),
 ("login/qr/key", {}),
 ("login/status", {}),
 ("login/refresh", {}),
 ("countries/code/list", {}),
 ("comment/new", {"id": "347230", "type": "0", "pageNo": "1", "pageSize": "5", "sortType": "1"}),
 ("comment/hot", {"id": "347230", "type": "0", "limit": "5"}),
 ("resource/like", {"id": "347230", "t": "1", "type": "0"}),
 ("hug/comment", {"uid": "1", "cid": "1", "sid": "347230"}),
 ("comment/hug/list", {"uid": "1", "cid": "1", "sid": "347230"}),
 ("user/cloud", {"limit": "5"}),
 ("user/cloud/del", {"id": "1"}),
 ("cloud/match", {"uid": "1", "sid": "1", "asid": "347230"}),
 ("cloud/import", {"song": "test", "fileType": "mp3", "fileSize": "1", "bitrate": "320", "md5": "x"}),
 ("dj/catelist", {}),
 ("dj/recommend", {}),
 ("dj/toplist", {"type": "hot", "limit": "5"}),
 ("dj/personalize/recommend", {}),
 ("dj/category/recommend", {}),
 ("aidj/content/rcmd", {}),
 ("dj/radio/hot", {"cateId": "1", "limit": "5"}),
 ("dj/recommend/type", {"type": "1"}),
 ("dj/detail", {"rid": "1"}),
 ("dj/program", {"rid": "1", "limit": "5"}),
 ("dj/program/detail", {"id": "1"}),
 ("dj/sub", {"rid": "1", "t": "1"}),
 ("mv/detail", {"mvid": "10930186"}),
 ("mv/url", {"id": "10930186", "r": "1080"}),
 ("mv/detail/info", {"mvid": "10930186"}),
 ("mv/all", {"area": "全部", "type": "全部", "order": "上升最快", "limit": "5"}),
 ("video/detail", {"id": "89ADDE33C0AAE8EC14B99F6750DB954D"}),
 ("video/url", {"id": "89ADDE33C0AAE8EC14B99F6750DB954D", "r": "1080"}),
 ("api/qqmusic/search", {"keyword": "晴天", "page": "1", "pageSize": "5"}),
 ("api/qqmusic/match", {"keyword": "晴天-周杰伦"}),
 ("api/qqmusic/lyric", {"id": "1", "name": "晴天", "artist": "周杰伦"}),
 ("api/unblock/netease", {"id": "347230"}),
]

def call(path, params):
    url = BASE + "/" + path + "?" + urllib.parse.urlencode(params)
    req = urllib.request.Request(url, headers=UA)
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            body = r.read().decode("utf-8", "ignore")
            return r.status, body
    except Exception as e:
        return getattr(e, "code", 0), str(e)

ok = fail = 0
fails = []
for path, params in ENDPOINTS:
    code, body = call(path, params)
    status = "OK  " if code == 200 else "FAIL"
    if code == 200: ok += 1
    else:
        fail += 1
        fails.append((path, code, body[:120]))
    snippet = body.replace("\n", " ")[:110]
    print(f"[{status}] {code:>3} {path:<32} {snippet}")

print(f"\n== {ok} ok / {fail} failed ==")
for f in fails: print("FAILED", f)
