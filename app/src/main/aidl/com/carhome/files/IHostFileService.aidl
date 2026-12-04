package com.carhome.files;

import com.carhome.files.IHostFileCallback;

/**
 * 桌面给容器里「跑跑文件」(com.paopao.files) 的真实存储接口。三条线同一份，改动只往末尾加并抬 apiVersion。
 * 返回 JSON 的方法出错时返回 {"error":"给人看的原因"}。
 */
interface IHostFileService {
    int apiVersion();

    /** {"granted":true|false} —— 没有就整页拦住。 */
    String storageAccess();
    /** 打开系统「所有文件访问」授权页；打不开返回 false。 */
    boolean requestStorageAccess();

    /** [{"id","kind":"download|internal|usb","label","path","total","free","removable"}] */
    String volumes();
    /** 卷有变化时推 "volumes" 事件（内容同 volumes()）。 */
    void watchVolumes(IHostFileCallback cb);
    void unwatchVolumes(IHostFileCallback cb);

    /** sort = name|time|size，desc 倒序。{"path","total","items":[{"name","path","dir","size","mtime","count"}]} */
    String list(String path, String sort, boolean desc, int offset, int limit);
    String stat(String path);

    /** roots 是路径 JSON 数组；推 "search.hits" {"items":[...]}、"search.done" {"total"}。返回任务号。 */
    long search(String rootsJson, String keyword, IHostFileCallback cb);

    /** 目标目录里会撞名的：[{"src","name","dir","srcSize","srcMtime","dstSize","dstMtime"}] */
    String findConflicts(String srcsJson, String dstDir);
    /**
     * op = copy|move；decisions = {"名字":"keep|skip|replace"}，keep = 加序号两个都留。
     * 推 "transfer.progress" {"done","total","current"}、"transfer.done" {"ok","failed":[...],"error"}。
     */
    long transfer(String op, String srcsJson, String dstDir, String decisionsJson, IHostFileCallback cb);
    /** 推 "delete.done" {"ok","failed":[...]}。 */
    long delete(String pathsJson, IHostFileCallback cb);
    void cancel(long taskId);

    /** {"path"} 或 {"error"} */
    String rename(String path, String newName);
    String mkdir(String parentDir, String name);

    /** mode = r|w；w 会建文件并清空。 */
    ParcelFileDescriptor openFd(String path, String mode);

    /** 安全弹出 U 盘；普通应用没有卸载权限时打开系统存储设置，返回 "settings"。 */
    String eject(String volumeId);

    /**
     * 装之前先看一眼：{"pkg","label","versionName","versionCode","size","icon"(PNG base64),
     * "installed":{"versionName","versionCode"}|null,"sameSigner":true|false|null,
     * "downgrade","member","abiOk"} 或 {"error","code"}。
     */
    String inspectApk(String path);
    /**
     * 装进跑跑容器。options = {"allowDowngrade":bool,"uninstallFirst":bool}。
     * 推 "install.stage" {"stage":"check|copy|install","copied","total"}、
     * "install.done" {"ok","pkg","label","code","message"}；code 沿用系统的 INSTALL_FAILED_* 名字，
     * 另有 NEED_MEMBERSHIP。
     */
    long installApk(String path, String optionsJson, IHostFileCallback cb);
    /** 在桌面上打开开通会员页。 */
    void openPaywall();
    /**
     * 列表里 APK 的小标签：{"路径":{"state":"new|same|update|older|conflict|bad","installedVersion"}}。
     * conflict = 已装的那份来源（签名）不同；只有已装过的才验签。
     */
    String apkStates(String pathsJson);
    /** 把容器里装着的应用开进分区（和全部应用里点开一样）；没装返回 false。 */
    boolean openApp(String pkg);

    /**
     * 网页传输（只收不给，存进真实的「下载」，同名加序号）。状态 JSON：
     * {"running","startedAt","port","addresses":[{"kind":"hotspot|wifi|other","label","ip","url"}],
     *  "receivedCount","receivedBytes","received":[{"name","size","time","renamedFrom","from","path"}],
     *  "active":[{"name","size","done","from"}]}；开不起来时多一个 "error"。
     */
    String httpStart();
    String httpStop();
    String httpState();
    /** 状态变化推 "http.state"（内容同 httpState()），传输中最多 3 次/秒。 */
    void watchHttp(IHostFileCallback cb);
    void unwatchHttp(IHostFileCallback cb);

    // ---- apiVersion 2：桌面把选文件交给跑跑文件 ----

    /**
     * 桌面正在等跑跑文件选的东西：{"id","purpose":"wallpaper|apk|plugin","title","exts":[...]}；
     * 没有就是 {}。有变化推 "pick.request"（内容同此）。
     */
    String pickRequest();
    void watchPick(IHostFileCallback cb);
    void unwatchPick(IHostFileCallback cb);
    /**
     * 选完：result = {"paths":[...]}（壁纸，可多张）、{"done":true}（APK / 功能包已在跑跑文件里装过）
     * 或 {"cancelled":true}。桌面随后把跑跑文件收回去、回到发起的那一页。
     */
    void pickDone(long id, String resultJson);
    /**
     * 装签名功能包（.ppmusic）。推 "plugin.done" {"ok","name","code","message"}；
     * code = NEED_MEMBERSHIP | INVALID。
     */
    long installPlugin(String path, IHostFileCallback cb);
}
