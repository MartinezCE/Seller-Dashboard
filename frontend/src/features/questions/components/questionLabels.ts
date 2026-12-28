import type { PriorityLevel, QuestionStatus } from '../types/questions.types'
import type { Tone } from '../../../shared/types/status.types'

export const PRIORITY_LEVEL_LABELS: Record<PriorityLevel, string> = {
  LOW: 'Baja',
  MEDIUM: 'Media',
  HIGH: 'Alta',
  CRITICAL: 'Crítica',
}

export const PRIORITY_LEVEL_TONES: Record<PriorityLevel, Tone> = {
  LOW: 'gray',
  MEDIUM: 'yellow',
  HIGH: 'red',
  CRITICAL: 'red',
}

export const QUESTION_STATUS_LABELS: Record<QuestionStatus, string> = {
  OPEN: 'Abierta',
  RESOLVED: 'Resuelta',
}

export const QUESTION_STATUS_TONES: Record<QuestionStatus, Tone> = {
  OPEN: 'yellow',
  RESOLVED: 'green',
}
