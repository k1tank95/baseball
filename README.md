# 타이밍 야구 (Timing Baseball)

Java Swing으로 만든 타이밍 타격 야구 게임입니다. 투수가 던지는 공을 보고
홈플레이트 근처에서 정확한 순간에 스윙하면 안타·홈런이 나옵니다.

## 실행 방법

JDK가 설치되어 있어야 합니다 (`java -version` 으로 확인). 없으면
[Adoptium Temurin](https://adoptium.net/) 등에서 JDK 17 이상을 설치하세요.

```bash
cd src
javac BaseballGame.java
java BaseballGame
```

## 조작

| 키 | 동작 |
|----|------|
| `Space` (또는 마우스 클릭) | 스윙 |
| `R` | 게임 재시작 |

## 규칙

- 공이 컨택 라인(점선) 근처에 올 때 스윙하면 타격, 빗나가면 헛스윙(스트라이크).
- 타이밍과 코스 정확도로 결과가 결정됩니다: 헛스윙 · 파울 · 인플레이 아웃 · 안타 · 2·3루타 · 홈런.
- 스윙하지 않은 공은 스트라이크존 통과 여부로 스트라이크/볼 판정.
- 3스트라이크 = 삼진 아웃, 4볼 = 볼넷 출루, 3아웃 = 이닝 종료.
- 9이닝 동안의 누적 득점이 최종 점수입니다.

## 구조

단일 파일 `src/BaseballGame.java` 안에 두 클래스가 있습니다.

- `BaseballGame` — JFrame을 띄우는 진입점.
- `GamePanel` — 게임 로직과 렌더링. 60FPS 타이머 루프로 갱신.

주요 메서드: `startPitch()`(투구 생성), `swing()`(컨택 품질 계산),
`advanceRunners()`/`walkAdvance()`(주루), `paintComponent()`(렌더링).

## 다듬어볼 만한 부분

- 난이도(구속 범위, `CONTACT_WINDOW`) 조절
- 변화구(좌우로 휘는 궤적) 추가
- 사운드 효과, 타격감 연출
- 상대 투수 AI / 9이닝 양 팀 경기로 확장
