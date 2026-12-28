import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ScoreBreakdownDetail } from './ScoreBreakdownDetail'

const breakdown = { waiting: 20, orderValue: 10, complaintKeyword: 30, orderStatus: 10 }

/**
 * jsdom doesn't apply the native `<details>` UA stylesheet (it never hides
 * the content via `display: none` when closed), so content presence alone
 * can't be asserted here. The `open` attribute is the reliable signal for
 * collapsed/expanded state in jsdom and is what the browser toggles too.
 */
describe('ScoreBreakdownDetail', () => {
  it('is collapsed by default', () => {
    const { container } = render(<ScoreBreakdownDetail breakdown={breakdown} />)

    expect(screen.getByText('¿Por qué esta prioridad?')).toBeInTheDocument()
    expect(container.querySelector('details')).not.toHaveAttribute('open')
  })

  it('opens when clicked and shows the breakdown rows, closing again on a second click', async () => {
    const user = userEvent.setup()
    const { container } = render(<ScoreBreakdownDetail breakdown={breakdown} />)

    const toggle = screen.getByText('¿Por qué esta prioridad?')
    await user.click(toggle)

    expect(container.querySelector('details')).toHaveAttribute('open')
    expect(screen.getByText('Espera')).toBeInTheDocument()
    expect(screen.getByText('20 pts')).toBeInTheDocument()
    expect(screen.getByText('Palabras de reclamo')).toBeInTheDocument()
    expect(screen.getByText('30 pts')).toBeInTheDocument()

    await user.click(toggle)
    expect(container.querySelector('details')).not.toHaveAttribute('open')
  })

  it('is reachable via the keyboard (native <summary> is focusable and Enter-activatable in real browsers)', async () => {
    const user = userEvent.setup()
    render(<ScoreBreakdownDetail breakdown={breakdown} />)

    await user.tab()
    expect(screen.getByText('¿Por qué esta prioridad?')).toHaveFocus()
  })
})
