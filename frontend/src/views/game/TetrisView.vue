<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

const canvasRef = ref(null)
const running = ref(false)
const paused = ref(false)
const gameOver = ref(false)
const score = ref(0)
const lines = ref(0)
const level = ref(1)
const bestScore = ref(Number(localStorage.getItem('tetris-best-score') || 0))

let canvas = null
let context = null
let animationId = 0
let lastDropTime = 0

const columns = 10
const rows = 20
const cellSize = 24
let board = []
let activePiece = null
let nextPiece = null

const shapes = {
  I: [[1, 1, 1, 1]],
  J: [[1, 0, 0], [1, 1, 1]],
  L: [[0, 0, 1], [1, 1, 1]],
  O: [[1, 1], [1, 1]],
  S: [[0, 1, 1], [1, 1, 0]],
  T: [[0, 1, 0], [1, 1, 1]],
  Z: [[1, 1, 0], [0, 1, 1]]
}

const colors = {
  I: '#72b7c6',
  J: '#6d86c8',
  L: '#d79a58',
  O: '#dac267',
  S: '#82b56b',
  T: '#aa7db8',
  Z: '#c96b62'
}

const pieceTypes = Object.keys(shapes)
const speedLabel = computed(() => {
  if (level.value >= 8) return '极速'
  if (level.value >= 5) return '快速'
  if (level.value >= 3) return '加速'
  return '标准'
})

function resizeCanvas() {
  if (!canvas) return
  const rect = canvas.getBoundingClientRect()
  const ratio = Math.min(window.devicePixelRatio || 1, 2)
  canvas.width = Math.round(rect.width * ratio)
  canvas.height = Math.round(rect.height * ratio)
  context.setTransform(ratio, 0, 0, ratio, 0, 0)
}

function createBoard() {
  board = Array.from({ length: rows }, () => Array(columns).fill(null))
}

function randomPiece() {
  const type = pieceTypes[Math.floor(Math.random() * pieceTypes.length)]
  const matrix = shapes[type].map((row) => [...row])
  return {
    type,
    matrix,
    x: Math.floor((columns - matrix[0].length) / 2),
    y: 0
  }
}

function resetGame() {
  createBoard()
  score.value = 0
  lines.value = 0
  level.value = 1
  running.value = true
  paused.value = false
  gameOver.value = false
  activePiece = randomPiece()
  nextPiece = randomPiece()
  lastDropTime = 0
}

function togglePause() {
  if (!running.value) return
  paused.value = !paused.value
}

function canPlace(piece, offsetX = 0, offsetY = 0, matrix = piece.matrix) {
  for (let y = 0; y < matrix.length; y += 1) {
    for (let x = 0; x < matrix[y].length; x += 1) {
      if (!matrix[y][x]) continue
      const boardX = piece.x + x + offsetX
      const boardY = piece.y + y + offsetY
      if (boardX < 0 || boardX >= columns || boardY >= rows) return false
      if (boardY >= 0 && board[boardY][boardX]) return false
    }
  }
  return true
}

function rotateMatrix(matrix) {
  return matrix[0].map((_, index) => matrix.map((row) => row[index]).reverse())
}

function rotatePiece() {
  if (!running.value || paused.value || activePiece.type === 'O') return
  const rotated = rotateMatrix(activePiece.matrix)
  const kickOffsets = [0, -1, 1, -2, 2]
  for (const offset of kickOffsets) {
    if (canPlace(activePiece, offset, 0, rotated)) {
      activePiece.matrix = rotated
      activePiece.x += offset
      return
    }
  }
}

function movePiece(offsetX) {
  if (!running.value || paused.value) return
  if (canPlace(activePiece, offsetX, 0)) activePiece.x += offsetX
}

function softDrop() {
  if (!running.value || paused.value) return
  if (canPlace(activePiece, 0, 1)) {
    activePiece.y += 1
  } else {
    lockPiece()
  }
}

function hardDrop() {
  if (!running.value || paused.value) return
  let distance = 0
  while (canPlace(activePiece, 0, 1)) {
    activePiece.y += 1
    distance += 1
  }
  score.value += distance * 2
  lockPiece()
}

function lockPiece() {
  activePiece.matrix.forEach((row, y) => {
    row.forEach((value, x) => {
      if (!value) return
      const boardY = activePiece.y + y
      const boardX = activePiece.x + x
      if (boardY >= 0) board[boardY][boardX] = activePiece.type
    })
  })
  clearLines()
  activePiece = nextPiece
  activePiece.x = Math.floor((columns - activePiece.matrix[0].length) / 2)
  activePiece.y = 0
  nextPiece = randomPiece()
  if (!canPlace(activePiece)) endGame()
}

function clearLines() {
  let cleared = 0
  for (let y = rows - 1; y >= 0; y -= 1) {
    if (board[y].every((cell) => cell !== null)) {
      board.splice(y, 1)
      board.unshift(Array(columns).fill(null))
      cleared += 1
      y += 1
    }
  }
  if (cleared === 0) return

  const rewards = [0, 100, 300, 500, 800]
  score.value += rewards[cleared] * level.value
  lines.value += cleared
  level.value = Math.min(10, 1 + Math.floor(lines.value / 10))
  if (score.value > bestScore.value) {
    bestScore.value = score.value
    localStorage.setItem('tetris-best-score', String(bestScore.value))
  }
}

function endGame() {
  running.value = false
  gameOver.value = true
  paused.value = false
  if (score.value > bestScore.value) {
    bestScore.value = score.value
    localStorage.setItem('tetris-best-score', String(bestScore.value))
  }
}

function handleKey(event) {
  const key = event.key.toLowerCase()
  if (['arrowup', 'arrowdown', 'arrowleft', 'arrowright', 'w', 'a', 's', 'd', ' ', 'enter'].includes(key)) {
    event.preventDefault()
  }
  if (key === 'arrowleft' || key === 'a') movePiece(-1)
  if (key === 'arrowright' || key === 'd') movePiece(1)
  if (key === 'arrowdown' || key === 's') softDrop()
  if (key === 'arrowup' || key === 'w') rotatePiece()
  if (key === ' ' || key === 'enter') hardDrop()
  if (key === 'p') togglePause()
}

function drawCell(x, y, type, ghost = false) {
  const px = x * cellSize
  const py = y * cellSize
  context.fillStyle = ghost ? 'rgba(220, 214, 180, 0.12)' : colors[type]
  context.fillRect(px + 1, py + 1, cellSize - 2, cellSize - 2)
  if (!ghost) {
    context.strokeStyle = 'rgba(255, 255, 255, 0.20)'
    context.strokeRect(px + 3, py + 3, cellSize - 6, cellSize - 6)
  }
}

function drawMatrix(piece, ghost = false) {
  piece.matrix.forEach((row, y) => {
    row.forEach((value, x) => {
      if (value) drawCell(piece.x + x, piece.y + y, piece.type, ghost)
    })
  })
}

function drawBoard() {
  if (!canvas || !context) return
  const rect = canvas.getBoundingClientRect()
  context.clearRect(0, 0, rect.width, rect.height)
  context.fillStyle = '#121a20'
  context.fillRect(0, 0, rect.width, rect.height)

  context.strokeStyle = 'rgba(183, 193, 177, 0.07)'
  context.lineWidth = 1
  for (let x = 0; x <= columns; x += 1) {
    context.beginPath()
    context.moveTo(x * cellSize, 0)
    context.lineTo(x * cellSize, rows * cellSize)
    context.stroke()
  }
  for (let y = 0; y <= rows; y += 1) {
    context.beginPath()
    context.moveTo(0, y * cellSize)
    context.lineTo(columns * cellSize, y * cellSize)
    context.stroke()
  }

  board.forEach((row, y) => {
    row.forEach((type, x) => {
      if (type) drawCell(x, y, type)
    })
  })

  if (activePiece) {
    const ghost = {
      ...activePiece,
      matrix: activePiece.matrix,
      x: activePiece.x,
      y: activePiece.y
    }
    while (canPlace(ghost, 0, 1)) ghost.y += 1
    drawMatrix(ghost, true)
    drawMatrix(activePiece)
  }

  if (paused.value || gameOver.value) {
    context.fillStyle = 'rgba(8, 12, 16, 0.72)'
    context.fillRect(0, 0, rect.width, rect.height)
    context.fillStyle = '#e4c97c'
    context.textAlign = 'center'
    context.font = 'bold 34px Microsoft YaHei'
    context.fillText(paused.value ? '暂停' : '游戏结束', rect.width / 2, rect.height / 2)
  }
}

function loop(time) {
  const dropInterval = Math.max(90, 700 - (level.value - 1) * 65)
  if (running.value && !paused.value && time - lastDropTime >= dropInterval) {
    softDrop()
    lastDropTime = time
  }
  drawBoard()
  animationId = requestAnimationFrame(loop)
}

onMounted(() => {
  canvas = canvasRef.value
  context = canvas.getContext('2d')
  resizeCanvas()
  window.addEventListener('resize', resizeCanvas)
  window.addEventListener('keydown', handleKey)
  resetGame()
  animationId = requestAnimationFrame(loop)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeCanvas)
  window.removeEventListener('keydown', handleKey)
  cancelAnimationFrame(animationId)
})
</script>

<template>
  <div class="tetris-page">
    <header class="tetris-header">
      <div>
        <p>霓虹方界</p>
        <h1>俄罗斯方块</h1>
      </div>
      <div class="header-actions">
        <button class="action-button" :disabled="gameOver || !running" @click="togglePause">
          {{ paused ? '继续' : '暂停' }}
        </button>
        <button class="action-button primary" @click="resetGame">重新开始</button>
      </div>
    </header>

    <main class="tetris-layout">
      <section class="board-panel">
        <canvas ref="canvasRef" class="tetris-canvas"></canvas>
      </section>

      <aside class="score-panel">
        <div class="score-item"><span>当前得分</span><strong>{{ score }}</strong></div>
        <div class="score-item"><span>最高得分</span><strong>{{ bestScore }}</strong></div>
        <div class="score-item"><span>消除行数</span><strong>{{ lines }}</strong></div>
        <div class="score-item"><span>等级 · 速度</span><strong>{{ level }} · {{ speedLabel }}</strong></div>

        <div class="control-title">操作说明</div>
        <div class="control-row"><b>← / →</b><span>左右移动</span></div>
        <div class="control-row"><b>↑ / W</b><span>旋转方块</span></div>
        <div class="control-row"><b>↓ / S</b><span>加速下落</span></div>
        <div class="control-row"><b>空格</b><span>直接落地</span></div>
        <div class="control-row"><b>P</b><span>暂停继续</span></div>

        <div class="mobile-controls">
          <button @pointerdown="movePiece(-1)">←</button>
          <button @pointerdown="rotatePiece">旋</button>
          <button @pointerdown="movePiece(1)">→</button>
          <button @pointerdown="softDrop">↓</button>
          <button @pointerdown="hardDrop">落</button>
        </div>
      </aside>
    </main>
  </div>
</template>

<style scoped>
.tetris-page {
  min-height: calc(100vh - 124px);
  padding: 20px;
  background: radial-gradient(circle at 78% 14%, rgba(114, 183, 198, 0.10), transparent 22%), linear-gradient(135deg, #151b22, #252f38 58%, #10151a);
  color: #ebe9df;
  border-radius: 8px;
}
.tetris-header { max-width: 760px; margin: 0 auto 14px; display: flex; align-items: end; justify-content: space-between; }
.tetris-header p { margin: 0 0 3px; color: #95a4ab; font-size: 12px; letter-spacing: 2px; }
.tetris-header h1 { margin: 0; font-family: Impact, 'Microsoft YaHei', sans-serif; font-size: 32px; letter-spacing: 3px; }
.header-actions { display: flex; gap: 8px; }
.action-button { height: 38px; padding: 0 14px; border: 1px solid #697780; border-radius: 4px; background: #26323a; color: #e1e6e8; cursor: pointer; }
.action-button.primary { border-color: #d4b96f; background: #d4b96f; color: #1d2326; font-weight: 700; }
.action-button:disabled { opacity: 0.45; cursor: default; }
.tetris-layout { max-width: 760px; margin: 0 auto; display: grid; grid-template-columns: 264px 220px; gap: 14px; }
.board-panel, .score-panel { border: 1px solid rgba(183, 193, 177, 0.14); background: rgba(8, 13, 17, 0.76); border-radius: 6px; }
.board-panel { width: 264px; padding: 12px; }
.tetris-canvas { display: block; width: 240px; height: 480px; border: 1px solid rgba(183, 193, 177, 0.12); background: #121a20; }
.score-panel { padding: 14px; }
.score-item { min-height: 58px; display: flex; flex-direction: column; justify-content: center; gap: 5px; border-bottom: 1px solid rgba(183, 193, 177, 0.10); }
.score-item span { color: #96a4a8; font-size: 12px; }
.score-item strong { color: #dbc67f; font-size: 18px; }
.control-title { height: 38px; display: flex; align-items: center; color: #96a4a8; font-size: 13px; }
.control-row { min-height: 36px; display: grid; grid-template-columns: 70px 1fr; align-items: center; border-top: 1px solid rgba(183, 193, 177, 0.08); }
.control-row b { color: #cbb873; font-size: 12px; }
.control-row span { color: #abb7ba; font-size: 12px; }
.mobile-controls { display: grid; grid-template-columns: repeat(5, 1fr); gap: 5px; margin-top: 12px; }
.mobile-controls button { height: 38px; border: 1px solid #526067; border-radius: 4px; background: #26323a; color: #e1e6e8; touch-action: none; }

@media (max-width: 620px) {
  .tetris-page { padding: 10px; }
  .tetris-layout { grid-template-columns: 264px minmax(180px, 1fr); }
  .tetris-header h1 { font-size: 25px; }
}
@media (max-width: 520px) {
  .tetris-layout { grid-template-columns: 1fr; justify-items: center; }
  .score-panel { width: 264px; }
}
</style>
