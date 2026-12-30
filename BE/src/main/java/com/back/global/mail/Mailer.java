package com.back.global.mail;

/** 메일을 보낸다. 어떤 수단으로 보내는지는 도메인이 알지 못한다. */
public interface Mailer {

    /**
     * 한 통을 보낼 자리를 먼저 잡는다. 메일이 나갈지 정하기 전에 불러야, 보낼 수 없을 때의 답이 받는 사람에 따라
     * 달라지지 않는다. 보내지 않으면 닫을 때 자리를 돌려준다.
     *
     * @throws com.back.global.exception.BusinessException 설정이 없거나 밀린 메일이 많으면 503
     */
    Slot open();

    /** 메일을 보내도록 설정됐는지. */
    boolean isReady();

    /**
     * 지금 보내고 결과를 알려 준다. 실패해도 예외를 던지지 않는다. 다시 보내는 것은 부른 쪽의 몫이다.
     * 받을 때까지 기다리므로 요청을 처리하는 중이나 트랜잭션 안에서 부르지 않는다.
     */
    Delivery deliver(Mail mail);

    enum Delivery {
        /** 메일 서버가 받았다. */
        ACCEPTED,
        /** 메일 서버가 이 주소를 거절했다. 다른 메일은 보낼 수 있다. */
        REFUSED,
        /** 메일 서버에 닿지 못했거나 서버의 문제다. 다른 메일도 마찬가지일 수 있다. */
        UNAVAILABLE
    }

    interface Slot extends AutoCloseable {

        /** 보내기를 맡기고 바로 돌아온다. 보냈는지는 알려 주지 않는다. 자리 하나로 한 통만 보낸다. */
        void send(Mail mail);

        @Override
        void close();
    }
}
