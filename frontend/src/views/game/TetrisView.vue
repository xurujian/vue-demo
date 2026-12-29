<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

const canvasRef = ref(null)
const previewRef = ref(null)
const running = ref(false)
const paused = ref(false)
const gameOver = ref(false)
const score = ref(0)
const lines = ref(0)
const level = ref(1)
const bestScore = ref(Number(localStorage.getItem('tetris-best-score') || 0))

let canvas = null
let previewCanvas = null
let context = null
let previewContext = null
let animationId = 0
let lastDropTime = 0

const columns = 10
const rows = 20
const cellSize = 24
let board = []
let current = null
let nextPiece = null
let bag = []

const SHAPES = {
  I: [[1, 1, 1, 1]],
  J: [[1, 0, 0], [1, 1, 1]],
  L: [[0, 0, 1], [1, 1, 1]],
  O: [[1, 1], [1, 1]],
  S: [[0, 1, 1], [1, 1, 0]],
  T: [[0, 1, 0], [1, 1, 1]],
  Z: [[1, 1, 0], [0, 1, 1]]
}

const COLORS = {
  I: '#69a7b8',
  J: '#6d82bd',
  L: '#d79b42',
  O: '#d5b866',
  S: '#86b668',
  T: '#9b82b7',
  Z: '#c96b62'
}

const dropLabel = computed(() => {
  if (level.value >= 8) return '极速'
  if (level.value >= 5) return '快速'
  if (level.value >= 3) return '加速'
  return '标准'
})

function resizeCanvas() {
  if (!canvas || !previewCanvas) return
  const ratio = Math.min(window.devicePixelRatio || 1, 2)
  const rect = canvas.getBoundingClientRect()
  canvas.width = Math.round(rect.width * ratio)
  canvas.height = Math.round(rect.height * ratio)
  context.setTransform(ratio, 0, 0, ratio, 0, 0)

  const previewRect = previewCanvas.getBoundingClientRect()
  previewCanvas.width = Math.round(previewRect.width * ratio)
  previewCanvas.height = Math.round(previewRect.height * ratio)
  previewContext.setTransform(ratio, 0, 0, ratio, 0, 0)
}

function emptyBoard() {
  return Array.from({ length: rows }, () => new Array(columns).fill(null))
}

function refillBag() {
  bag = ['I', 'J', 'L', 'O', 'S', 'T', 'Z']
  for (let i = bag.length - 1; i > 0; i -= 1) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[bag[i], bag[j]] = [bag[j], bag[i]]
  }
}

function takePiece() {
  if (bag.length === 0) refillBag()
  const type = bag.pop()
  const shape = SHAPES[type].map((row) => [...row])
  return {
    type,
    shape,
    x: Math.floor((columns - shape[0].length) / 2),
    y: 0
  }
}

function resetGame() {
  board = emptyBoard()
  bag = []
  score.value = 0
  lines.value = 0
  level.value = 1
  paused.value = false
  gameOver.value = false
  running.value = true
  current = takePiece()
  nextPiece = takePiece()
  lastDropTime = 0
}

function togglePause() {
  if (!running.value) return
  paused.value = !paused.value
}

function collides(piece, offsetX = 0, offsetY = 0, shape = piece.shape) {
  for (let y = 0; y < shape.length; y += 1) {
    for (let x = 0; x < shape[y].length; x += 1) {
      if (!shape[y][x]) continue
      const boardX = piece.x + x + offsetX
      const boardY = piece.y + y + offsetY
      if (boardX < 0 || boardX >= columns || boardY >= rows) return true
      if (boardY >= 0 && board[boardY][boardX]) return true
    }
  }
  return false
}

function movePiece(deltaX) {
  if (!running.value || paused.value || gameOver.value) return
  if (!collides(current, deltaX, 0)) current.x += deltaX
}

function rotateMatrix(matrix) {
  return matrix[0].map((_, columnIndex) => matrix.map((row) => row[columnIndex]).reverse())
}

function rotatePiece() {
  if (!running.value || paused.value || gameOver.value || current.type === 'O') return
  const rotated = rotateMatrix(current.shape)
  for (const offset of [0, -1, 1, -2, 2]) {
    if (!collides(current, offset, 0, rotated)) {
      current.shape = rotated
      current.x += offset
      return
    }
  }
}

function mergePiece() {
  current.shape.forEach((row, y) => {
    row.forEach((value, x) => {
      if (!value) return
      const boardY = current.y + y
      const boardX = current.x + x
      if (boardY >= 0) board[boardY][boardX] = current.type
    })
  })
}

function clearLines() {
  let cleared = 0
  for (let y = rows - 1; y >= 0; y -= 1) {
    if (board[y].every(Boolean)) {
      board.splice(y, 1)
      board.unshift(new Array(columns).fill(null))
      cleared += 1
      y += 1
    }
  }
  if (cleared === 0) return

  lines.value += cleared
  const lineScores = [0, 100, 300, 500, 800]
  score.value += lineScores[cleared] * level.value
  level.value = Math.min(10, 1 + Math.floor(lines.value / 10))
  if (score.value > bestScore.value) {
    bestScore.value = score.value
    localStorage.setItem('tetris-best-score', String(bestScore.value))
  }
}

function spawnNextPiece() {
  mergePiece()
  clearLines()
  current = nextPiece
  current.x = Math.floor((columns - current.shape[0].length) / 2)
  current.y = 0
  nextPiece = takePiece()
  if (collides(current)) endGame()
}

function softDrop() {
  if (!running.value || paused.value || gameOver.value) return
  if (!collides(current, 0, 1)) {
    current.y += 1
  } else {
    spawnNextPiece()
  }
}

function hardDrop() {
  if (!running.value || paused.value || gameOver.value) return
  let distance = 0
  while (!collides(current, 0, distance + 1)) distance += 1
  current.y += distance
  score.value += distance * 2
  spawnNextPiece()
}

function endGame() {
  running.value = false
  paused.value = false
  gameOver.value = true
  if (score.value > bestScore.value) {
    bestScore.value = score.value
    localStorage.setItem('tetris-best-score', String(bestScore.value))
  }
}

function ghostY() {
  let distance = 0
  while (!collides(current, 0, distance + 1)) distance += 1
  return current.y + distance
}

function handleKey(event) {
  const key = event.key.toLowerCase()
  if (['arrowleft', 'arrowright', 'arrowdown', 'arrowup', ' ', 'a', 'd', 's', 'w'].includes(key)) {
    event.preventDefault()
  }
  if (key === 'arrowleft' || key === 'a') movePiece(-1)
  if (key === 'arrowright' || key === 'd') movePiece(1)
  if (key === 'arrowdown' || key === 's') softDrop()
  if (key === 'arrowup' || key === 'w') rotatePiece()
  if (key === ' ') hardDrop()
  if (key === 'p') togglePause()
}

function drawCell(targetContext, x, y, color, size = cellSize, ghost = false) {
  targetContext.globalAlpha = ghost ? 0.22 : 1
  targetContext.fillStyle = color
  targetContext.fillRect(x * size + 1, y * size + 1, size - 2, size - 2)
  targetContext.fillStyle = ghost ? color : 'rgba(255, 255, 255, 0.12)'
  targetContext.fillRect(x * size + 3, y * size + 3, size - 6, 3)
  targetContext.globalAlpha = 1
}

function drawBoard() {
  if (!canvas || !context) return
  const rect = canvas.getBoundingClientRect()
  context.clearRect(0, 0, rect.width, rect.height)

  context.fillStyle = '#111915'
  context.fillRect(0, 0, rect.width, rect.height)
  context.strokeStyle = 'rgba(153, 188, 132, 0.09)'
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
      if (type) drawCell(context, x, y, COLORS[type])
    })
  })

  if (current) {
    const ghost = ghostY()
    current.shape.forEach((row, y) => {
      row.forEach((value, x) => {
        if (!value) return
        if (current.y + y >= 0) {
          drawCell(context, current.x + x, ghost + y, COLORS[current.type], cellSize, true)
        }
      })
    })

    current.shape.forEach((row, y) => {
      row.forEach((value, x) => {
        if (!value) return
        if (current.y + y >= 0) drawCell(context, current.x + x, current.y + y, COLORS[current.type])
      })
    })
  }

  if (paused.value) drawOverlay('暂停')
  if (gameOver.value) drawOverlay('游戏结束')
}

function drawPreview() {
  if (!previewCanvas || !previewContext) return
  previewContext.clearRect(0, 0, 120, 120)
  previewContext.fillStyle = '#111915'
  previewContext.fillRect(0, 0, 120, 120)
  if (!nextPiece) return

  const size = 18
  const width = nextPiece.shape[0].length * size
  const height = nextPiece.shape.length * size
  const offsetX = (120 - width) / 2
  const offsetY = (120 - height) / 2
  nextPiece.shape.forEach((row, y) => {
    row.forEach((value, x) => {
      if (!value) return
      previewContext.fillStyle = COLORS[nextPiece.type]
      previewContext.fillRect(offsetX + x * size + 1, offsetY + y * size + 1, size - 2, size - 2)
    })
  })
}

function drawOverlay(text) {
  const rect = canvas.getBoundingClientRect()
  context.fillStyle = 'rgba(8, 14, 12, 0.72)'
  context.fillRect(0, 0, rect.width, rect.height)
  context.fillStyle = '#e8d08a'
  context.textAlign = 'center'
  context.font = 'bold 34px Microsoft YaHei'
  context.fillText(text, rect.width / 2, rect.height / 2)
}

function loop(time) {
  const dropInterval = Math.max(90, 780 - (level.value - 1) * 70)
  if (running.value && !paused.value && time - lastDropTime >= dropInterval) {
    softDrop()
    lastDropTime = time
  }
  drawBoard()
  drawPreview()
  animationId = requestAnimationFrame(loop)
}

onMounted(() => {
  canvas = canvasRef.value
  previewCanvas = previewRef.value
  context = canvas.getContext('2d')
  previewContext = previewCanvas.getContext('2d')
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
        <p>方阵工坊</p>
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
        <canvas ref="previewRef" class="preview-canvas"></canvas>
        <div class="preview-label">下一个方块</div>

        <div class="score-item"><span>当前得分</span><strong>{{ score }}</strong></div>
        <div class="score-item"><span>最高得分</span><strong>{{ bestScore }}</strong></div>
        <div class="score-item"><span>消除行数</span><strong>{{ lines }}</strong></div>
        <div class="score-item"><span>等级</span><strong>{{ level }} · {{ dropLabel }}</strong></div>

        <div class="control-title">操作</div>
        <div class="control-row"><b>← / →</b><span>移动</span></div>
        <div class="control-row"><b>↑ / W</b><span>旋转</span></div>
        <div class="control-row"><b>↓ / S</b><span>软降</span></div>
        <div class="control-row"><b>空格</b><span>硬降</span></div>

        <div class="mobile-controls">
          <button @pointerdown="movePiece(-1)">←</button>
          <button @pointerdown="rotatePiece">旋</button>
          <button @pointerdown="movePiece(1)">→</button>
          <button @pointerdown="softDrop">下</button>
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
  background: radial-gradient(circle at 18% 12%, rgba(105, 167, 184, 0.10), transparent 24%), linear-gradient(135deg, #171d22 0%, #263039 58%, #11171a 100%);
  color: #ebe8dc;
  border-radius: 8px;
}
.tetris-header { max-width: 620px; margin: 0 auto 14px; display: flex; align-items: end; justify-content: space-between; }
.tetris-header p { margin: 0 0 3px; color: #929ba7; font-size: 12px; letter-spacing: 2px; }
.tetris-header h1 { margin: 0; font-family: Georgia, 'Times New Roman', 'Songti SC', serif; font-size: 32px; letter-spacing: 4px; }
.header-actions { display: flex; gap: 8px; }
.action-button { height: 38px; padding: 0 14px; border: 1px solid #69766d; border-radius: 4px; background: #26332e; color: #dfe7dc; cursor: pointer; }
.action-button.primary { border-color: #d0ad63; background: #d0ad63; color: #1b211d; font-weight: 700; }
.action-button:disabled { opacity: 0.45; cursor: default; }
.tetris-layout { max-width: 620px; margin: 0 auto; display: grid; grid-template-columns: 264px 220px; gap: 14px; }
.board-panel,
.score-panel { border: 1px solid rgba(216, 184, 102, 0.16); background: rgba(11, 14, 18, 0.72); border-radius: 6px; }
.board-panel { width: 264px; padding: 12px; }
.tetris-canvas { display: block; width: 240px; height: 480px; border: 1px solid rgba(153, 188, 132, 0.12); background: #111915; }
.score-panel { padding: 14px; }
.preview-canvas { display: block; width: 120px; height: 120px; margin: 0 auto; border: 1px solid rgba(216, 184, 102, 0.12); }
.preview-label { margin-top: 6px; color: #98a69a; font-size: 12px; text-align: center; }
.score-item { min-height: 54px; display: flex; flex-direction: column; justify-content: center; gap: 4px; border-bottom: 1px solid rgba(216, 184, 102, 0.10); }
.score-item span { color: #98a69a; font-size: 12px; }
.score-item strong { color: #dbc37f; font-size: 16px; }
.control-title { height: 38px; display: flex; align-items: center; color: #98a69a; font-size: 12px; }
.control-row { min-height: 34px; display: grid; grid-template-columns: 74px 1fr; align-items: center; border-top: 1px solid rgba(216, 184, 102, 0.08); }
.control-row b { color: #e1c778; font-size: 12px; }
.control-row span { color: #adb5bf; font-size: 12px; }
.mobile-controls { display: grid; grid-template-columns: repeat(5, 1fr); gap: 5px; margin-top: 10px; }
.mobile-controls button { height: 36px; border: 1px solid #4a515b; border-radius: 4px; background: #272d35; color: #e8e8e2; touch-action: none; }

@media (max-width: 620px) {
  .tetris-page { padding: 10px; }
  .tetris-header h1 { font-size: 25px; }
  .tetris-layout { grid-template-columns: 1fr; justify-items: center; }
  .score-panel { width: 264px; }
}
</style>
