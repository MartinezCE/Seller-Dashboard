import type { PriorityLevel, QuestionStatus } from './questions.types'

/** Request/response contracts for the questions API (GET/POST/PATCH /api/*questions*). */

export type ScoreBreakdown = {
  waiting: number
  orderValue: number
  complaintKeyword: number
  orderStatus: number
}

export type Question = {
  id: string
  orderId: string
  orderItemId: string | null
  orderItemTitle: string | null
  buyerName: string
  /** Only populated in the Ops global queue; null for a seller's own queue (implicitly a single seller). */
  sellerName: string | null
  text: string
  answer: string | null
  status: QuestionStatus
  createdAt: string
  answeredAt: string | null
  score: number
  level: PriorityLevel
  breakdown: ScoreBreakdown
}

export type QuestionPage = {
  questions: Question[]
  page: number
  size: number
  total: number
}

export type QuestionQueueFilters = {
  unresolved?: boolean
  /** Same HIGH/CRITICAL criterion as the "Urgentes" metrics card. */
  urgentOnly?: boolean
  page?: number
  size?: number
}
