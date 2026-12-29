<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

const difficulties = {
  easy: { name: '初级', rows: 12, columns: 12, mines: 18 },
  medium: { name: '中级', rows: 16, columns: 20, mines: 60 },
  hard: { name: '高级', rows: 20, columns: 30, mines: 120 }
}

const difficulty = ref('easy')
const board = ref([])
const started = ref(false)
const finished = ref(false)
const won = ref(false)
const seconds = ref(0)
const flags = ref(0)

let timer = null

const config = computed(() => difficulties[difficulty.value])
const mineLeft = computed(() => Math.max(0, config.value.mines - flags.value))

function neighbors(row, column) {
  const result = []
  for (let rowOffset = -1; rowOffset <= 1; rowOffset += 1) {
    for (let columnOffset = -1; columnOffset <= 1; columnOffset += 1) {
      if (rowOffset === 0 && columnOffset === 0) continue
      const nextRow = row + rowOffset
      const nextColumn = column + columnOffset
      if (nextRow >= 0 && nextRow < config.value.rows && nextColumn >= 0 && nextColumn < config.value.columns) {
        result.push(board.value[nextRow][nextColumn])
      }
    }
  }
  return result
}

function createBoard() {
  board.value = Array.from({ length: config.value.rows }, (_, row) =>
    Array.from({ length: config.value.columns }, (_, column) => ({
      row,
      column,
      mine: false,
      revealed: false,
      flagged: false,
      adjacent: 0
    }))
  )
}

function placeMines(safeRow, safeColumn) {
  const safe = new Set()
  for (let rowOffset = -1; rowOffset <= 1; rowOffset += 1) {
    for (let columnOffset = -1; columnOffset <= 1; columnOffset += 1) {
      const row = safeRow + rowOffset
      const column = safeColumn + columnOffset
      if (row >= 0 && row < config.value.rows && column >= 0 && column < config.value.columns) {
        safe.add(`${row}:${column}`)
      }
    }
  }

  let placed = 0
  while (placed < config.value.mines) {
    const row = Math.floor(Math.random() * config.value.rows)
    const column = Math.floor(Math.random() * config.value.columns)
    const cell = board.value[row][column]
    if (!cell.mine && !safe.has(`${row}:${column}`)) {
      cell.mine = true
      placed += 1
    }
  }

  board.value.flat().forEach((cell) => {
    if (!cell.mine) {
      cell.adjacent = neighbors(cell.row, cell.column).filter((item) => item.mine).length
    }
  })
}

function startTimer() {
  if (timer) return
  timer = setInterval(() => {
    if (seconds.value < 999) seconds.value += 1
  }, 1000)
}

function stopTimer() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

function resetGame() {
  stopTimer()
  seconds.value = 0
  flags.value = 0
  started.value = false
  finished.value = false
  won.value = false
  createBoard()
}

function revealCell(cell) {
  if (finished.value || cell.flagged || cell.revealed) return
  if (!started.value) {
    placeMines(cell.row, cell.column)
    started.value = true
    startTimer()
  }

  if (cell.mine) {
    cell.revealed = true
    finished.value = true
    won.value = false
    stopTimer()
    board.value.flat().forEach((item) => {
      if (item.mine) item.revealed = true
    })
    return
  }

  revealArea(cell)
  checkWin()
}

function revealArea(cell) {
  if (cell.revealed || cell.flagged || cell.mine) return
  cell.revealed = true
  if (cell.adjacent === 0) {
    neighbors(cell.row, cell.column).forEach((item) => revealArea(item))
  }
}

function toggleFlag(cell) {
  if (finished.value || cell.revealed) return
  if (!started.value) {
    started.value = true
    startTimer()
  }
  if (!cell.flagged && flags.value >= config.value.mines) return
  cell.flagged = !cell.flagged
  flags.value += cell.flagged ? 1 : -1
}

function handleContextMenu(event, cell) {
  event.preventDefault()
  toggleFlag(cell)
}

function checkWin() {
  const unopenedSafeCells = board.value
    .flat()
    .filter((cell) => !cell.mine)
    .every((cell) => cell.revealed)
  if (unopenedSafeCells) {
    finished.value = true
    won.value = true
    stopTimer()
  }
}

function changeDifficulty(value) {
  difficulty.value = value
  resetGame()
}

onMounted(resetGame)

onBeforeUnmount(stopTimer)
</script>

<template>
  <div class="mine-page">
    <header class="mine-header">
      <div>
        <p>雷区指挥部</p>
        <h1>扫雷</h1>
      </div>
      <button class="reset-button" @click="resetGame">重新开始</button>
    </header>

    <main class="mine-layout">
      <section class="mine-board-panel">
        <div class="status-bar">
          <div class="status-item">
            <span>剩余地雷</span>
            <strong>{{ String(mineLeft).padStart(3, '0') }}</strong>
          </div>
          <div class="face-button" :class="{ won, lost: finished && !won }" @click="resetGame">
            {{ won ? '胜' : finished ? '爆' : started ? '战' : '新' }}
          </div>
          <div class="status-item right">
            <span>用时</span>
            <strong>{{ String(seconds).padStart(3, '0') }}</strong>
          </div>
        </div>

        <div
          class="mine-grid"
          :class="`difficulty-${difficulty}`"
          :style="{
            gridTemplateColumns: `repeat(${config.columns}, 28px)`,
            gridTemplateRows: `repeat(${config.rows}, 28px)`
          }"
        >
          <button
            v-for="cell in board.flat()"
            :key="`${cell.row}-${cell.column}`"
            class="mine-cell"
            :class="{
              revealed: cell.revealed,
              flagged: cell.flagged,
              mine: cell.revealed && cell.mine,
              [`number-${cell.adjacent}`]: cell.revealed && !cell.mine && cell.adjacent > 0
            }"
            @click="revealCell(cell)"
            @contextmenu="handleContextMenu($event, cell)"
          >
            <span v-if="cell.flagged && !cell.revealed">旗</span>
            <span v-else-if="cell.revealed && cell.mine">雷</span>
            <span v-else-if="cell.revealed && cell.adjacent > 0">{{ cell.adjacent }}</span>
          </button>
        </div>

        <div v-if="finished" class="result-banner" :class="{ success: won }">
          {{ won ? `扫雷成功，用时 ${seconds} 秒` : '触雷失败，请重新开始' }}
        </div>
      </section>

      <aside class="mine-panel">
        <div class="panel-title">难度选择</div>
        <button
          v-for="(item, key) in difficulties"
          :key="key"
          class="difficulty-button"
          :class="{ active: difficulty === key }"
          @click="changeDifficulty(key)"
        >
          <span>{{ item.name }}</span>
          <b>{{ item.columns }} × {{ item.rows }}</b>
          <small>{{ item.mines }} 雷</small>
        </button>

        <div class="legend">
          <div><span class="legend-box closed"></span><b>未探测</b></div>
          <div><span class="legend-box opened"></span><b>安全区域</b></div>
          <div><span class="legend-box flagged">旗</span><b>插旗标记</b></div>
        </div>

        <div class="tip">左键打开格子，右键插旗或取消插旗。</div>
      </aside>
    </main>
  </div>
</template>

<style scoped>
.mine-page {
  min-height: calc(100vh - 124px);
  padding: 20px;
  background: radial-gradient(circle at 18% 12%, rgba(197, 183, 139, 0.10), transparent 24%), linear-gradient(135deg, #1b2022, #30383a 58%, #121719);
  color: #e9e7de;
  border-radius: 8px;
}
.mine-header { max-width: 900px; margin: 0 auto 14px; display: flex; align-items: end; justify-content: space-between; }
.mine-header p { margin: 0 0 3px; color: #9da7a4; font-size: 12px; letter-spacing: 2px; }
.mine-header h1 { margin: 0; font-family: Georgia, 'Times New Roman', 'Songti SC', serif; font-size: 32px; letter-spacing: 5px; }
.reset-button { height: 38px; padding: 0 14px; border: 1px solid #d2b66f; border-radius: 4px; background: #d2b66f; color: #202425; font-weight: 700; cursor: pointer; }
.mine-layout { max-width: 900px; margin: 0 auto; display: grid; grid-template-columns: minmax(420px, 1fr) 220px; gap: 14px; }
.mine-board-panel, .mine-panel { border: 1px solid rgba(210, 182, 111, 0.14); background: rgba(10, 14, 15, 0.72); border-radius: 6px; }
.mine-board-panel { min-width: 0; padding: 12px; overflow: auto; }
.mine-panel { padding: 14px; }
.status-bar { height: 64px; display: grid; grid-template-columns: 1fr 54px 1fr; align-items: center; margin: 0 auto 12px; max-width: 520px; }
.status-item { display: flex; flex-direction: column; gap: 4px; color: #99a39f; font-size: 12px; }
.status-item.right { text-align: right; }
.status-item strong { color: #d8bc72; font-size: 24px; font-variant-numeric: tabular-nums; }
.face-button { width: 44px; height: 44px; display: grid; place-items: center; border: 1px solid #707b78; border-radius: 50%; background: #2c3534; color: #d9c57f; font-weight: 700; cursor: pointer; }
.face-button.won { border-color: #93b876; color: #b5d094; }
.face-button.lost { border-color: #c96b62; color: #e08b82; }
.mine-grid { width: max-content; max-width: none; margin: 0 auto; display: grid; gap: 2px; padding: 8px; border: 1px solid rgba(210, 182, 111, 0.10); background: #1a2221; }
.mine-cell { width: 28px; height: 28px; padding: 0; border: 1px solid #56615d; border-radius: 2px; background: #303936; color: #e8e7dd; font-size: 13px; font-weight: 700; cursor: pointer; box-shadow: inset 1px 1px rgba(255, 255, 255, 0.05); }
.mine-cell.revealed { border-color: #252d2b; background: #222927; box-shadow: none; cursor: default; }
.mine-cell.flagged { color: #d8bc72; background: #3a4034; }
.mine-cell.mine { color: #f1eee2; background: #a85b55; }
.mine-cell.number-1 { color: #72aeca; }
.mine-cell.number-2 { color: #8eb778; }
.mine-cell.number-3 { color: #d28b76; }
.mine-cell.number-4 { color: #9d8cc9; }
.mine-cell.number-5 { color: #cbb873; }
.mine-cell.number-6 { color: #72b2a7; }
.mine-cell.number-7 { color: #d4d4cf; }
.mine-cell.number-8 { color: #a5aaa6; }
.result-banner { max-width: 520px; height: 42px; display: grid; place-items: center; margin: 10px auto 0; border: 1px solid #9a5d58; color: #daa49e; font-size: 13px; }
.result-banner.success { border-color: #7f9c66; color: #bdd0a7; }
.panel-title { height: 38px; display: flex; align-items: center; color: #99a39f; font-size: 13px; }
.difficulty-button { width: 100%; min-height: 58px; display: grid; grid-template-columns: 1fr auto; gap: 3px 8px; margin-bottom: 7px; padding: 8px 10px; border: 1px solid #4b5753; border-radius: 4px; background: #25302d; color: #bbc3bf; text-align: left; cursor: pointer; }
.difficulty-button span { font-weight: 700; }
.difficulty-button b { color: #d2bb76; font-size: 12px; }
.difficulty-button small { grid-column: 1 / -1; color: #87938f; }
.difficulty-button.active { border-color: #d2b66f; background: #34392f; }
.legend { display: grid; gap: 8px; margin-top: 14px; padding-top: 12px; border-top: 1px solid rgba(210, 182, 111, 0.10); }
.legend div { display: grid; grid-template-columns: 28px 1fr; align-items: center; gap: 8px; color: #99a39f; font-size: 12px; }
.legend-box { width: 24px; height: 24px; display: grid; place-items: center; border: 1px solid #56615d; background: #303936; }
.legend-box.opened { border-color: #252d2b; background: #222927; }
.legend-box.flagged { color: #d8bc72; background: #3a4034; }
.tip { margin-top: 14px; color: #87938f; font-size: 12px; line-height: 1.7; }

@media (max-width: 850px) {
  .mine-layout { grid-template-columns: 1fr; }
  .mine-board-panel { max-width: 100%; }
  .mine-panel { width: 100%; }
  .mine-grid.difficulty-medium,
  .mine-grid.difficulty-hard { margin-left: 0; margin-right: 0; }
}
@media (max-width: 520px) {
  .mine-page { padding: 10px; }
  .mine-header h1 { font-size: 25px; }
  .mine-grid { transform-origin: left top; }
}
</style>
