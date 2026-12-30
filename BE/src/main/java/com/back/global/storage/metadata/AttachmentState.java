package com.back.global.storage.metadata;

/** 업로드 파일의 게시글 귀속 여부. */
public enum AttachmentState {
    /** 올릴 주소를 내줬고 아직 다 올렸다는 확인을 하지 않았다. */
    UPLOADING,
    /** 올리기를 마쳤지만 아직 글에 붙지 않았다. */
    TEMPORARY,
    ATTACHED,
    /** 만료돼 지우는 중이다. 실제 파일이 이미 없을 수 있어 글에 붙일 수 없다. */
    DELETING
}
