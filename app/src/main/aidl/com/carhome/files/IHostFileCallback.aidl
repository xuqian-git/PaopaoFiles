package com.carhome.files;

/** 桌面推给跑跑文件的事件；type 见 HostFileService 注释，json 是事件内容。 */
oneway interface IHostFileCallback {
    void onEvent(String type, String json);
}
