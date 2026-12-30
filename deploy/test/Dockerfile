FROM python:3.13-alpine
ARG BEHAVIOR
ARG VERSION
ARG REVISION
ENV BEHAVIOR=$BEHAVIOR VERSION=$VERSION PYTHONUNBUFFERED=1
LABEL org.opencontainers.image.revision=$REVISION
COPY fake_app.py /
# 바로 꺼지라는 신호를 받는다.
STOPSIGNAL SIGINT
CMD ["python", "/fake_app.py"]
