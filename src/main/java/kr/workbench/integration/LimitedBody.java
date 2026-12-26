package kr.workbench.integration;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

// 응답 헤더의 길이를 신뢰하지 않고 실제 수신량을 검사한 뒤에만 버퍼에 넘긴다.
final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
    static final int SMALL_JSON = 1 << 20;
    static final int LAYER_JSON = 20 << 20;

    private final HttpResponse.BodySubscriber<byte[]> body = HttpResponse.BodySubscribers.ofByteArray();
    private Flow.Subscription subscription;
    private int remaining;

    LimitedBody(int limit) { remaining = limit; }

    @Override public CompletionStage<byte[]> getBody() { return body.getBody(); }

    @Override public void onSubscribe(Flow.Subscription source) {
        subscription = source;
        body.onSubscribe(source);
    }

    @Override public void onNext(List<ByteBuffer> buffers) {
        if (remaining < 0) return;
        for (var buffer : buffers) {
            if (buffer.remaining() > remaining) {
                remaining = -1;
                subscription.cancel();
                body.onError(new IOException("외부 서비스 응답 크기가 제한을 초과했습니다."));
                return;
            }
            remaining -= buffer.remaining();
        }
        body.onNext(buffers);
    }

    @Override public void onError(Throwable error) {
        if (remaining >= 0) body.onError(error);
    }

    @Override public void onComplete() {
        if (remaining >= 0) body.onComplete();
    }
}
