import { tradeRequest } from '@/utils/request'

/**
 * 打开客服会话（每个用户复用最近一个会话）：POST /service/ticket
 * 请求体 { orderId? }
 */
export function openServiceTicket(data) {
  return tradeRequest.post('/service/ticket', data || {})
}

/**
 * 拉取会话消息：GET /service/messages?ticketId=&afterId=
 * afterId 为空时返回全部消息；传最后一条消息 id 可增量拉取（轮询用）
 */
export function fetchServiceMessages(ticketId, afterId, silent = false) {
  return tradeRequest.get('/service/messages', {
    params: { ticketId, ...(afterId ? { afterId } : {}) },
    silent
  })
}

/**
 * 用户发送消息：POST /service/message
 * 请求体 { ticketId, content }，返回 { messages, needHuman }
 */
export function sendServiceMessage(data) {
  return tradeRequest.post('/service/message', data)
}

/**
 * 客服工作台会话列表：GET /service/tickets?needHuman=
 * needHuman 为空查全部；1-只看待人工
 */
export function fetchServiceTickets(params, silent = false) {
  return tradeRequest.get('/service/tickets', { params, silent })
}

/**
 * 客服回复消息：POST /service/staff-message
 * 请求体 { ticketId, content }
 */
export function staffReplyServiceMessage(data) {
  return tradeRequest.post('/service/staff-message', data)
}
