# geo-workbench 공간정보 API

[전자정부 표준프레임워크 5.0 실행환경](https://www.egovframe.go.kr/docs/5.0/egovframe-runtime/)을 사용하는 Java 17 공간정보 API다. [공식 예제](https://github.com/eGovFramework/egovframe-template-simple-backend/blob/v5.0.1/pom.xml)처럼 eGovFrame Boot 부모 POM을 사용한다. 이 프로젝트의 [pom.xml](pom.xml)은 부모와 공통 서비스 모듈 `egovframe-rte-fdl-cmmn`에 [5.0.1 정식 버전](https://github.com/eGovFramework/egovframe-runtime/releases/tag/v5.0.1-Final)을 지정하고 [GeoTools](https://docs.geotools.org/) 34.4를 연결한다. 검수·신고 서비스는 `EgovAbstractServiceImpl`의 업무 예외 처리와 한국어 메시지 리소스를 사용한다. 정부기관 적합성 심사는 별도 절차다.

JDK 17과 Maven 3.9에서 `mvn -q -B -ntp package`로 테스트와 빌드를 실행한 뒤 `java -jar target/geo-workbench.jar`로 시작한다. 데스크톱 빌드는 같은 `pom.xml`과 `src`를 별도 작업 폴더에 복사하고 프론트엔드 빌드 파일을 `src/main/resources/static`에 넣는다. 웹 서버 프로필은 별도 Java 호스트에서 실행한다. 정적 웹 페이지를 게시하는 것만으로 Java API가 배포되지는 않는다.

## 소스 구성

|경로|역할|
|---|---|
|[web](src/main/java/kr/workbench/web)|기존 17개 HTTP 요청의 주소, 메서드, 응답 형식과 오류 처리|
|[service](src/main/java/kr/workbench/service)|주소 배치 처리, 공간 분석, 파일 접근, 브리핑 근거 생성, 검수 검증|
|[domain](src/main/java/kr/workbench/domain)|좌표계 변환, 도형 스냅, 지번·검색 범위 검증|
|[integration](src/main/java/kr/workbench/integration)|브이월드, geocoder-kr, 모델 호출, 공간 파일 변환|
|[repository](src/main/java/kr/workbench/repository)와 [db](src/main/resources/db)|저장소의 JDBC 파라미터 바인딩과 초기화·질의 SQL|
|[config](src/main/java/kr/workbench/config)와 [security](src/main/java/kr/workbench/security)|실행 프로필, DB 연결, CORS, 로컬 출처 및 웹 사용량 제한, 오류 정보 필터링|

서버는 시작할 때 SQLite에만 [기록 테이블](src/main/resources/db/sqlite.sql)을 준비한다. PostGIS 초기화는 관리자가 별도로 실행한다. 일반 요청은 [상태](src/main/resources/db/health.sql), [검수 저장](src/main/resources/db/insert-event.sql), [근접 도형](src/main/resources/db/nearby.sql), [벡터 타일](src/main/resources/db/tile.sql) 네 질의를 사용한다.

## 실행 설정

- 기본 local 프로필은 127.0.0.1의 임의 포트에서 시작하고 Windows 브라우저를 연다. 포트 고정은 LOCAL_PORT, 브라우저 생략은 BROWSER=false로 설정한다. 검수 기록은 사용자 홈의 `.geo-workbench/app.db`에 남는다. GIS_FOLDER에 지정한 폴더 바로 아래의 SHP와 GPKG만 읽는다.
- SPRING_PROFILES_ACTIVE=web은 PORT, DB_URL(JDBC PostgreSQL), DB_USER, DB_PASSWORD, WEB_ORIGIN(HTTPS)을 사용한다. 국내 리전에서만 실제 데이터를 처리하고 해외 프록시를 경유하지 않는다. 운영용 DB에서 `src/main/resources/db/postgis.sql`을 먼저 실행한다. DB가 없으면 헬스체크는 503을 반환한다.
- VWORLD_KEY는 환경변수로 지정한다. 요청별 X-VWorld-Key가 우선한다. 웹 POST 체험은 서버 프로세스의 접속 IP별 한국 시간 하루 20회다. 프록시를 쓰면 실제 접속자 IP를 전달하도록 신뢰 구간에서 구성한다. 재시작 시 초기화된다. 파일 20MB, 1회 1,000건을 적용한다. SENTRY_DSN 지정 시 원문 없는 오류 이벤트를 보낸다.
- [geocoder.gimi9.com](https://geocoder.gimi9.com/)과 [gisman/geocoder-kr](https://github.com/gisman/geocoder-kr)을 참고했다. 별도 실행하는 geocoder-kr은 [CC BY-NC 4.0](https://github.com/gisman/geocoder-kr/blob/main/LICENSE)에 따라 저작자 표시와 비상업적 이용 조건을 지켜야 무료다. 상업적 사용은 제공자와 별도 협의한다. 서비스와 DB를 재배포하지 않는다.
- GEOCODER_KR_URL은 국내 설치 주소로 지정한다. local 기본값은 http://127.0.0.1:4002 이며 web에서는 비어 있으면 브이월드를 사용한다. 사이드카 미응답이나 미일치 시 브이월드로 전환한다. 실제 주소 입력 전에 외부 조회 허용 여부를 확인한다.

## API 사용

기본 경로는 `/api`이다. GET 이외에는 JSON을 POST한다. 경위도는 경도, 위도 순서다.

|경로|입력과 역할|
|---|---|
|GET /health, GET /tiles/{z}/{x}/{y}.pbf|DB SELECT 1, PostGIS geo_features의 parcels 레이어|
|/geocode, /reverse|address와 type(ROAD 또는 PARCEL), 역조회는 lon과 lat|
|/batch/read, /batch|multipart file(CSV 또는 XLSX)에서 행을 읽고 rows, column, type으로 처리한다. 실패 행은 properties.error를 확인한다.|
|/convert|from, to, points 좌표 쌍 배열. 4326, 3857, 5186 지원|
|/parcels|district 법정동 코드 10자리, lots 지번 목록, search가 참이면 형상도 요청|
|/layer|layer, bbox 또는 geometry 또는 district|
|/dissolve, /export|4326 GeoJSON features. 출력 시 format(csv, shp, gpkg), epsg 지정|
|/snap|target, references 도형과 epsg, sync. postgis가 참이면 색인에서 0.5m 이내 기준 추가. 결과는 5186 단위|
|GET /files, POST /files|목록 조회 후 file 이름으로 로컬 데이터 읽기|
|/reviews, /feedback|검수 및 오답 신고 객체 저장|

공간 통합 테스트는 초기화한 별도 로컬 PostGIS에 PG_TEST_URL, PGPASSWORD를 지정한다. 합성 도형 2개를 삽입하므로 운영 DB를 사용하지 않는다.

## 위치 브리핑

`POST /api/brief`는 lon, lat, zoom, selected_pnu, bbox, demo만 근거로 사용한다. 기본값은 로컬 Ollama의 http://127.0.0.1:11434/v1 과 qwen3:8b다. LLM_URL, LLM_MODEL, LLM_API_KEY를 지정할 수 있다. 루프백 외부는 운영자가 국내 처리와 로그 보관 위치를 확인한 HTTPS 서비스에서만 LLM_REGION=KR로 설정한다. 연결 실패 시 좌표 기반 결과로 전환한다. AI 출력은 원자료와 대조한다.

## Supabase 서울 DB 권한 설정

운영자 권한으로 전용 프로젝트의 SQL 편집기에서 [postgis.sql](src/main/resources/db/postgis.sql)을 실행한다. PostGIS는 public 또는 extensions 스키마에 있어야 한다. 기존 테이블을 삭제하지 않으며 여러 번 실행할 수 있다. [Supabase 행 보안 지침](https://supabase.com/docs/guides/database/postgres/row-level-security)에 따라 두 테이블의 행 수준 보안을 켜고 anon, authenticated의 직접 권한을 제거한다.

서버 전용 일반 로그인 역할을 별도로 만들고 `GRANT geo_workbench_api TO 서버로그인역할;`에서 실제 역할명을 사용한다. 로그인 역할은 소유자, 관리자, BYPASSRLS 권한이 없어야 한다. 비밀번호를 소스나 SQL 기록에 넣지 않는다. 서버는 geo_features 조회와 geo_events의 검수·신고 추가만 수행한다. 데이터 적재는 별도의 관리 작업이다.

DB_USER는 해당 로그인 역할, DB_PASSWORD는 서버 비밀 설정, DB_URL은 Supabase의 서울 PostgreSQL 연결 주소를 JDBC 형식으로 사용한다. 인증서 검증을 위해 sslmode=verify-full과 신뢰 루트 인증서 경로를 적용한다. API 상태 확인 뒤 합성 필지 조회와 검수 기록 저장을 별도로 확인한다. 상태 확인은 SELECT 1만 검사한다.

## 배포 이미지

[컨테이너 워크플로](https://github.com/jsb3182/geo-workbench-backend/actions/workflows/container.yml)는 백엔드 소스 변경 시 격리된 빈 PostGIS에서 권한, 상태 조회, 검수 저장, 근접 경계 조회를 검사한다. 성공 시 `ghcr.io/jsb3182/geo-workbench-backend:<전체 커밋 SHA>`로 게시한다. 배포할 때 검증한 버전의 다이제스트를 지정한다. 패키지 읽기 권한이 필요한 경우 서버에 해당 패키지의 읽기 전용 권한을 부여한다. 이미지 자체에 DB 비밀값이나 공간 데이터는 없다.

## 서버 검증

- [웹 계약 검사](src/test/java/kr/workbench/WebContractTest.java)는 API 17개의 경로와 요청 방식, 허용된 출처, 하위 경로의 요청 제한, 검수 예외와 DB 장애 응답을 확인한다. 좌표는 유한한 JSON 숫자 4개여야 하며 경도와 위도 범위를 지켜야 한다.
- 일반 검사는 `mvn -q -B -ntp test`로 실행한다. 별도 로컬 PostgreSQL에 anon과 authenticated 역할을 만들고 postgis.sql을 두 번 적용한 후 PG_TEST_URL과 PGPASSWORD를 지정하면 PostgisTest까지 실행한다. 이 검사는 시험용 행을 삽입하므로 독립된 임시 DB를 사용한다.
- 공개 통계지도와 챗봇의 교통 자료는 [배포 수집기](https://github.com/jsb3182/geo-workbench-infra/blob/main/scripts/traffic-db.mjs)에서 별도로 관리한다. Java 애플리케이션의 검수 DB에는 교통정보나 ITS 키를 넣지 않는다.
