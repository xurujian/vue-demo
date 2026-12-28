<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'

const GAME_SECONDS = 45
const GRID_SIZE = 9

const running = ref(false)
const finished = ref(false)
const timeLeft = ref(GAME_SECONDS)
const score = ref(0)
const caught = ref(0)
const combo = ref(0)
const lives = ref(3)
const activeIndex = ref(-1)
const ghostType = ref('common')
const logText = ref('准备好后，点亮第一盏灯笼。')

let tickTimer = null
let spawnTimer = null

const bestScore = ref(Number(localStorage.getItem('ghost-game-best') || 0))
const progress = computed(() => (timeLeft.value / GAME_SECONDS) * 100)

const ghostKinds = {
  common: { name: '夜鬼', symbol: '鬼', points: 10, color: '#75a94f' },
  rare: { name: '魂将', symbol: '魂', points: 18, color: '#d79b42' },
  boss: { name: '厉鬼', symbol: '煞', points: 30, color: '#b95f66' }
}

function clearTimers() {
  if (tickTimer) clearInterval(tickTimer)
  if (spawnTimer) clearInterval(spawnTimer)
  tickTimer = null
  spawnTimer = null
}

function randomIndex() {
  let next = Math.floor(Math.random() * GRID_SIZE)
  if (GRID_SIZE > 1 && next === activeIndex.value) {
    next = (next + 1) % GRID_SIZE
  }
  return next
}

function chooseGhost() {
  const roll = Math.random()
  if (roll > 0.9) return 'boss'
  if (roll > 0.68) return 'rare'
  return 'common'
}

function spawnGhost() {
  if (!running.value) return
  activeIndex.value = randomIndex()
  ghostType.value = chooseGhost()
  logText.value = `${ghostKinds[ghostType.value].name}现身了，快抓！`
}

function finishGame() {
  running.value = false
  finished.value = true
  activeIndex.value = -1
  clearTimers()

  if (score.value > bestScore.value) {
    bestScore.value = score.value
    localStorage.setItem('ghost-game-best', String(bestScore.value))
  }
  logText.value = score.value >= 300
    ? '巡夜圆满，妖气已被压制！'
    : '巡夜结束，继续修行后再来挑战。'
}

function startGame() {
  clearTimers()
  running.value = true
  finished.value = false
  timeLeft.value = GAME_SECONDS
  score.value = 0
  caught.value = 0
  combo.value = 0
  lives.value = 3
  activeIndex.value = -1
  logText.value = '巡夜开始，留意棋盘上的鬼影！'

  spawnGhost()
  spawnTimer = setInterval(spawnGhost, 780)
  tickTimer = setInterval(() => {
    timeLeft.value -= 1
    if (timeLeft.value <= 0) finishGame()
  }, 1000)
}

function catchGhost(index) {
  if (!running.value) return

  if (index === activeIndex.value) {
    const kind = ghostKinds[ghostType.value]
    combo.value += 1
    const comboBonus = Math.min(combo.value - 1, 10)
    const gained = kind.points + comboBonus * 2
    score.value += gained
    caught.value += 1
    logText.value = `抓到${kind.name}，连击 x${combo.value}，+${gained}`
    activeIndex.value = -1

    if (caught.value % 5 === 0) {
      lives.value = Math.min(3, lives.value + 1)
    }
  } else {
    combo.value = 0
    lives.value -= 1
    logText.value = '点空了，鬼气反扑，失去 1 点心力！'
    if (lives.value <= 0) finishGame()
  }
}

onBeforeUnmount(clearTimers)
</script>

<template>
  <div class="ghost-game">
    <section class="game-header">
      <div>
        <p class="eyebrow">长安夜巡</p>
        <h1>抓鬼试炼</h1>
      </div>
      <el-button type="primary" :disabled="running" @click="startGame">
        {{ finished ? '再次巡夜' : running ? '巡夜中' : '开始巡夜' }}
      </el-button>
    </section>

    <section class="game-layout">
      <div class="battlefield">
        <el-progress
          :percentage="progress"
          :stroke-width="8"
          :show-text="false"
          :color="timeLeft > 10 ? '#bf8a43' : '#b95f66'"
        />

        <div class="ghost-grid">
          <button
            v-for="index in GRID_SIZE"
            :key="index - 1"
            class="ghost-cell"
            :class="{ active: running && activeIndex === index - 1 }"
            :disabled="!running"
            aria-label="巡夜地点"
            @click="catchGhost(index - 1)"
          >
            <span v-if="running && activeIndex === index - 1" class="ghost">
              <span class="ghost-shadow"></span>
              <span
                class="ghost-mark"
                :style="{ backgroundColor: ghostKinds[ghostType].color }"
              >{{ ghostKinds[ghostType].symbol }}</span>
            </span>
            <span v-else class="lantern">灯</span>
          </button>
        </div>

        <div class="battle-log">
          <span class="log-dot" :class="{ live: running }"></span>
          {{ logText }}
        </div>
      </div>

      <aside class="game-panel">
        <div class="stat-grid">
          <div class="stat">
            <span>剩余时间</span>
            <strong>{{ timeLeft }}s</strong>
          </div>
          <div class="stat">
            <span>累计积分</span>
            <strong>{{ score }}</strong>
          </div>
          <div class="stat">
            <span>连击</span>
            <strong>x{{ combo }}</strong>
          </div>
          <div class="stat">
            <span>最高积分</span>
            <strong>{{ bestScore }}</strong>
          </div>
        </div>

        <div class="life-row">
          <span>心力</span>
          <div>
            <span v-for="heart in 3" :key="heart" class="heart" :class="{ empty: heart > lives }">●</span>
          </div>
        </div>

        <div class="rank-list">
          <div class="rank-title">鬼物图鉴</div>
          <div v-for="item in ghostKinds" :key="item.name" class="rank-item">
            <span class="rank-mark" :style="{ backgroundColor: item.color }">{{ item.symbol }}</span>
            <span>{{ item.name }}</span>
            <strong>+{{ item.points }}</strong>
          </div>
        </div>

        <div v-if="finished" class="finish-result">
          <span>本次抓鬼</span>
          <strong>{{ caught }} 只</strong>
        </div>
      </aside>
    </section>
  </div>
</template>

<style scoped>
.ghost-game {
  min-height: calc(100vh - 124px);
  padding: 20px;
  background:
    radial-gradient(circle at 18% 20%, rgba(191, 138, 67, 0.12), transparent 22%),
    linear-gradient(145deg, #17231f 0%, #26372f 58%, #151c19 100%);
  border-radius: 8px;
  color: #e8e2d4;
}

.game-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  max-width: 980px;
  margin: 0 auto 18px;
}

.eyebrow {
  margin: 0 0 4px;
  color: #b9c6a7;
  font-size: 12px;
  letter-spacing: 2px;
}

.game-header h1 {
  margin: 0;
  font-family: Georgia, 'Times New Roman', 'Songti SC', serif;
  font-size: 32px;
  letter-spacing: 4px;
}

.game-layout {
  display: grid;
  grid-template-columns: minmax(420px, 700px) 260px;
  gap: 18px;
  max-width: 980px;
  margin: 0 auto;
}

.battlefield,
.game-panel {
  border: 1px solid rgba(220, 200, 157, 0.18);
  background: rgba(13, 24, 20, 0.72);
  box-shadow: 0 18px 50px rgba(7, 11, 9, 0.25);
}

.battlefield {
  padding: 18px;
  border-radius: 6px;
}

.ghost-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin: 16px auto 12px;
  max-width: 560px;
}

.ghost-cell {
  position: relative;
  aspect-ratio: 1.25;
  border: 1px solid rgba(220, 200, 157, 0.2);
  border-radius: 6px;
  background:
    linear-gradient(rgba(255, 255, 255, 0.025), rgba(255, 255, 255, 0.025)),
    repeating-linear-gradient(90deg, #2a382f 0 30px, #25342b 30px 60px);
  cursor: pointer;
  overflow: hidden;
  transition: transform 0.12s, border-color 0.12s, background-color 0.12s;
}

.ghost-cell:not(:disabled):hover {
  border-color: rgba(224, 187, 118, 0.65);
  transform: translateY(-2px);
}

.ghost-cell.active {
  border-color: #d4ad65;
  background: radial-gradient(circle, rgba(183, 143, 74, 0.28), transparent 68%), #26372f;
}

.lantern {
  display: inline-grid;
  place-items: center;
  width: 54px;
  height: 54px;
  border: 2px solid #a17a45;
  border-radius: 50%;
  color: #f0d59a;
  background: #3f493d;
  font-family: Georgia, 'Times New Roman', 'Songti SC', serif;
  font-size: 20px;
  box-shadow: 0 0 18px rgba(191, 138, 67, 0.12);
}

.ghost {
  position: relative;
  display: inline-grid;
  place-items: center;
  width: 76px;
  height: 76px;
}

.ghost-shadow {
  position: absolute;
  bottom: 2px;
  width: 58px;
  height: 12px;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.35);
}

.ghost-mark {
  z-index: 1;
  display: inline-grid;
  place-items: center;
  width: 58px;
  height: 58px;
  border-radius: 50% 50% 42% 42%;
  color: #fff;
  font-family: Georgia, 'Times New Roman', 'Songti SC', serif;
  font-size: 25px;
  box-shadow: 0 8px 22px rgba(0, 0, 0, 0.28);
}

.battle-log {
  min-height: 44px;
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px 12px;
  border-top: 1px solid rgba(220, 200, 157, 0.12);
  color: #c9c5b7;
  font-size: 13px;
}

.log-dot {
  width: 7px;
  height: 7px;
  flex: 0 0 auto;
  border-radius: 50%;
  background: #6f796f;
}

.log-dot.live {
  background: #d1a55d;
  box-shadow: 0 0 10px #d1a55d;
}

.game-panel {
  padding: 14px;
  border-radius: 6px;
}

.stat-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  border: 1px solid rgba(220, 200, 157, 0.12);
}

.stat {
  min-height: 72px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 5px;
  padding: 10px;
  border-right: 1px solid rgba(220, 200, 157, 0.12);
  border-bottom: 1px solid rgba(220, 200, 157, 0.12);
}

.stat:nth-child(2n) { border-right: 0; }
.stat:nth-child(n + 3) { border-bottom: 0; }

.stat span {
  color: #939d91;
  font-size: 12px;
}

.stat strong {
  color: #e4c98c;
  font-size: 20px;
}

.life-row {
  height: 52px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid rgba(220, 200, 157, 0.12);
  color: #aeb8a8;
  font-size: 13px;
}

.heart {
  margin-left: 6px;
  color: #b95f66;
  font-size: 14px;
}

.heart.empty {
  color: #526057;
}

.rank-list {
  padding-top: 14px;
}

.rank-title {
  margin-bottom: 8px;
  color: #aeb8a8;
  font-size: 13px;
}

.rank-item {
  height: 44px;
  display: grid;
  grid-template-columns: 34px 1fr auto;
  align-items: center;
  gap: 8px;
  border-top: 1px solid rgba(220, 200, 157, 0.08);
  font-size: 13px;
}

.rank-mark {
  display: inline-grid;
  place-items: center;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  color: #fff;
}

.rank-item strong {
  color: #cbaa68;
}

.finish-result {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid rgba(220, 200, 157, 0.12);
  color: #aeb8a8;
  font-size: 13px;
}

.finish-result strong {
  color: #e4c98c;
  font-size: 18px;
}

@media (max-width: 900px) {
  .ghost-game { padding: 12px; }
  .game-layout { grid-template-columns: 1fr; }
  .game-panel { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
  .life-row { border-bottom: 0; }
  .rank-list { grid-column: 1 / -1; }
}

@media (prefers-reduced-motion: reduce) {
  .ghost-mark,
  .ghost-cell,
  .log-dot.live {
    animation: none;
    transition: none;
  }
}

@media (max-width: 560px) {
  .game-header h1 { font-size: 25px; }
  .ghost-grid { gap: 6px; }
  .ghost-cell { aspect-ratio: 1; }
  .lantern { width: 42px; height: 42px; }
  .ghost { width: 58px; height: 58px; }
  .ghost-mark { width: 48px; height: 48px; }
  .game-panel { grid-template-columns: 1fr; }
}
</style>
