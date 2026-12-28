import { useState, type FormEvent } from 'react'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { Button } from '../../../shared/components/Button'
import { formatDateTime } from '../../../shared/format'
import { getHttpStatus } from '../../../shared/api/httpError'
import { useAnswerQuestion } from '../hooks/useAnswerQuestion'
import { useResolveQuestion } from '../hooks/useResolveQuestion'
import type { Question } from '../types/questions.dto'
import { PRIORITY_LEVEL_LABELS, PRIORITY_LEVEL_TONES, QUESTION_STATUS_LABELS, QUESTION_STATUS_TONES } from './questionLabels'
import { ScoreBreakdownDetail } from './ScoreBreakdownDetail'

const ANSWER_MAX_LENGTH = 2000

function errorMessageFor(status: number | undefined): string {
  if (status === 409) {
    return 'La pregunta ya fue resuelta mientras tanto.'
  }
  if (status === 400) {
    return 'No se pudo enviar la respuesta. Revisá el texto.'
  }
  return 'No se pudo completar la acción. Intentá de nuevo.'
}

/**
 * A single question with its score/level/breakdown and, when open, a form to
 * answer (auto-resolves) or resolve without answering. Text is rendered as
 * plain text (React escapes it by default — never dangerouslySetInnerHTML),
 * per the rule that buyer-provided text is untrusted.
 */
export function QuestionCard({ question, orderId }: { question: Question; orderId: string }) {
  const [answerText, setAnswerText] = useState('')
  const answerMutation = useAnswerQuestion(orderId)
  const resolveMutation = useResolveQuestion(orderId)
  const isOpen = question.status === 'OPEN'
  const activeError = answerMutation.isError
    ? answerMutation.error
    : resolveMutation.isError
      ? resolveMutation.error
      : null

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!answerText.trim()) {
      return
    }
    answerMutation.mutate(
      { id: question.id, answer: answerText },
      { onSuccess: () => setAnswerText('') },
    )
  }

  function handleResolve() {
    resolveMutation.mutate(question.id)
  }

  return (
    <div id={`question-${question.id}`} className="flex flex-col gap-3 rounded-lg border border-gray-200 bg-white p-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          {question.orderItemTitle && (
            <p className="text-xs text-gray-500">Sobre: {question.orderItemTitle}</p>
          )}
          <p className="whitespace-pre-wrap text-sm text-gray-900">{question.text}</p>
          <p className="mt-1 text-xs text-gray-500">{formatDateTime(question.createdAt)}</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <StatusBadge label={QUESTION_STATUS_LABELS[question.status]} tone={QUESTION_STATUS_TONES[question.status]} />
          <StatusBadge
            label={`Prioridad ${PRIORITY_LEVEL_LABELS[question.level]} (${question.score})`}
            tone={PRIORITY_LEVEL_TONES[question.level]}
          />
        </div>
      </div>

      <ScoreBreakdownDetail breakdown={question.breakdown} />

      {question.answer && (
        <div className="rounded-lg bg-gray-50 p-3">
          <p className="text-xs font-semibold tracking-wide text-gray-500">Respuesta</p>
          <p className="mt-1 whitespace-pre-wrap text-sm text-gray-900">{question.answer}</p>
          {question.answeredAt && (
            <p className="mt-1 text-xs text-gray-500">{formatDateTime(question.answeredAt)}</p>
          )}
        </div>
      )}

      {isOpen && (
        <form onSubmit={handleSubmit} className="flex flex-col gap-2">
          <label htmlFor={`answer-${question.id}`} className="text-sm font-medium text-gray-900">
            Responder
          </label>
          <textarea
            id={`answer-${question.id}`}
            value={answerText}
            onChange={(event) => setAnswerText(event.target.value)}
            maxLength={ANSWER_MAX_LENGTH}
            rows={3}
            className="rounded-lg border border-gray-200 px-3 py-2 text-sm text-gray-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700"
            placeholder="Escribí tu respuesta…"
          />
          {activeError && (
            <p role="alert" className="text-sm text-red-700">
              {errorMessageFor(getHttpStatus(activeError))}
            </p>
          )}
          <div className="flex flex-wrap gap-3">
            <Button
              type="submit"
              isLoading={answerMutation.isPending}
              disabled={!answerText.trim()}
            >
              Enviar respuesta
            </Button>
            <Button type="button" variant="secondary" onClick={handleResolve} isLoading={resolveMutation.isPending}>
              Marcar como resuelta
            </Button>
          </div>
        </form>
      )}
    </div>
  )
}
