import React, { useEffect, useState, useCallback } from 'react'
import LiveTerminal from './components/LiveTerminal.jsx'

export default function App() {
  const [numberOfShifts, setNumberOfShifts] = useState(2)
  const [secondsPerShift, setSecondsPerShift] = useState(12)
  const [submitting, setSubmitting] = useState(false)
  const [uiError, setUiError] = useState('')
  const [terminalOpen, setTerminalOpen] = useState(false)

  const [data, setData] = useState({
    status: 'idle',
    currentShift: '—',
    shiftIndex: 0,
    numberOfShifts: 2,
    secondsPerShift: 12,
    elapsedSeconds: 0,
    incomingOrders: 0,
    completedOrders: 0,
    onTimeOrders: 0,
    lateOrders: 0,
    onTimeRate: 0,
    targetAchieved: false,
    error: '',
    stations: [
      { station: 'PIZZA', chefName: 'Not started', state: 'idle', activeOrderId: 0, queueSize: 0 },
      { station: 'BURGER', chefName: 'Not started', state: 'idle', activeOrderId: 0, queueSize: 0 },
      { station: 'NOODLE', chefName: 'Not started', state: 'idle', activeOrderId: 0, queueSize: 0 },
    ],
    handoverMessages: [],
    events: [],
  })

  const fetchStatus = useCallback(async () => {
    try {
      const res = await fetch('/api/kitchen/status')
      if (!res.ok) {
        throw new Error(`Status request failed (${res.status})`)
      }
      const json = await res.json()
      setData(json)
      if (json.status === 'error' && json.error) {
        setUiError(json.error)
      }
    } catch (err) {
      setUiError(`Backend connection error: ${err.message}`)
    }
  }, [])

  useEffect(() => {
    fetchStatus()
  }, [fetchStatus])

  useEffect(() => {
    const intervalMs = data.status === 'running' ? 400 : 2000
    const timer = setInterval(() => {
      fetchStatus()
    }, intervalMs)
    return () => clearInterval(timer)
  }, [data.status, fetchStatus])

  const startSimulation = async (shifts, seconds) => {
    setUiError('')
    setSubmitting(true)
    try {
      const res = await fetch('/api/kitchen/run', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ numberOfShifts: shifts, secondsPerShift: seconds }),
      })
      const body = await res.json().catch(() => ({}))
      if (!res.ok) {
        setUiError(body.error || `Failed to start kitchen simulation (${res.status})`)
      } else {
        await fetchStatus()
      }
    } catch (err) {
      setUiError(`Failed to reach Java backend: ${err.message}`)
    } finally {
      setSubmitting(false)
    }
  }

  const handleCustomSubmit = (e) => {
    e.preventDefault()
    const s = parseInt(numberOfShifts, 10)
    const sec = parseInt(secondsPerShift, 10)
    if (Number.isNaN(s) || s < 1 || s > 10) {
      setUiError('Number of shifts must be between 1 and 10.')
      return
    }
    if (Number.isNaN(sec) || sec < 6 || sec > 60) {
      setUiError('Seconds per shift must be between 6 and 60.')
      return
    }
    startSimulation(s, sec)
  }

  const isRunning = data.status === 'running'
  const targetClass =
    data.completedOrders === 0 ? 'pending' : data.targetAchieved ? 'pass' : 'fail'
  const targetText =
    data.completedOrders === 0
      ? 'Awaiting orders'
      : data.targetAchieved
      ? 'Target achieved (≥ 95%)'
      : 'Target not achieved (< 95%)'

  return (
    <div className={`app-shell${terminalOpen ? ' terminal-open' : ''}`}>
      <header>
        <img src="/late-plate.svg" alt="The Late Plate Kitchen" />
        <nav>
          <a href="#controls">Simulation</a>
          <a href="#floor">Kitchen floor</a>
          <a href="#activity">Activity</a>
        </nav>
        <div className="row" style={{ gap: 16 }}>
          <button
            type="button"
            role="switch"
            aria-checked={terminalOpen}
            className={`terminal-toggle${terminalOpen ? ' on' : ''}`}
            onClick={() => setTerminalOpen((o) => !o)}
          >
            <span>Live terminal</span>
            <span className="toggle-track" aria-hidden="true">
              <span className="toggle-knob" />
            </span>
          </button>
          <a href="#floor">
            ● &nbsp; {isRunning ? `${data.currentShift} shift live` : data.status === 'completed' ? 'Completed' : 'Ready'} ↘
          </a>
        </div>
      </header>

      <main>
        <small>Northbridge Students’ Union</small>
        <h1>
          Late nights.
          <br />
          <em>Hot plates.</em>
        </h1>
        <p>
          Concurrent Java 21 kitchen simulation. Dedicated BlockingQueues for Pizza, Burger, and Noodle stations with automatic Day/Night chef rotation.
        </p>
        <button
          type="button"
          className="cta"
          disabled={isRunning || submitting}
          onClick={() => startSimulation(2, 12)}
        >
          {isRunning ? 'Simulation running…' : 'Start Quick Demonstration'}
        </button>
      </main>

      <section id="controls">
        <small>01 &nbsp; / &nbsp; Simulation controls</small>
        <div className="row">
          <h2>Run the kitchen</h2>
          <span className={`target-badge ${targetClass}`}>{targetText}</span>
        </div>

        <form className="controls-panel" onSubmit={handleCustomSubmit}>
          <label>
            Number of shifts (1–10)
            <div className="stepper">
              <button
                type="button"
                aria-label="Decrease shifts"
                disabled={isRunning || Number(numberOfShifts) <= 1}
                onClick={() => setNumberOfShifts((v) => Math.max(1, Number(v) - 1))}
              >
                −
              </button>
              <input
                type="number"
                min="1"
                max="10"
                value={numberOfShifts}
                onChange={(e) => setNumberOfShifts(e.target.value)}
                disabled={isRunning}
              />
              <button
                type="button"
                aria-label="Increase shifts"
                disabled={isRunning || Number(numberOfShifts) >= 10}
                onClick={() => setNumberOfShifts((v) => Math.min(10, Number(v) + 1))}
              >
                +
              </button>
            </div>
          </label>
          <label>
            Seconds per shift (6–60)
            <div className="stepper">
              <button
                type="button"
                aria-label="Decrease seconds per shift"
                disabled={isRunning || Number(secondsPerShift) <= 6}
                onClick={() => setSecondsPerShift((v) => Math.max(6, Number(v) - 1))}
              >
                −
              </button>
              <input
                type="number"
                min="6"
                max="60"
                value={secondsPerShift}
                onChange={(e) => setSecondsPerShift(e.target.value)}
                disabled={isRunning}
              />
              <button
                type="button"
                aria-label="Increase seconds per shift"
                disabled={isRunning || Number(secondsPerShift) >= 60}
                onClick={() => setSecondsPerShift((v) => Math.min(60, Number(v) + 1))}
              >
                +
              </button>
            </div>
          </label>
          <button type="submit" className="cta" disabled={isRunning || submitting}>
            {isRunning ? 'Running…' : 'Start Custom Simulation'}
          </button>
          <button
            type="button"
            disabled={isRunning || submitting}
            onClick={() => {
              setNumberOfShifts(2)
              setSecondsPerShift(12)
              startSimulation(2, 12)
            }}
          >
            Quick Demo (2 × 12s)
          </button>
        </form>
        {uiError && <div className="error-banner">{uiError}</div>}

        <div className="grid stats-grid">
          <article>
            <small>Incoming orders</small>
            <span className="stat-value">{data.incomingOrders}</span>
            <small style={{ letterSpacing: 0, textTransform: 'none', color: '#bdc3cb' }}>Generated by producer</small>
          </article>
          <article>
            <small>Completed orders</small>
            <span className="stat-value">{data.completedOrders}</span>
            <small style={{ letterSpacing: 0, textTransform: 'none', color: '#bdc3cb' }}>
              On-time: {data.onTimeOrders} · Late: {data.lateOrders}
            </small>
          </article>
          <article>
            <small>On-time rate</small>
            <span className="stat-value">
              {data.completedOrders > 0 ? `${Number(data.onTimeRate).toFixed(1)}%` : '—'}
            </span>
            <small style={{ letterSpacing: 0, textTransform: 'none', color: '#bdc3cb' }}>Target: 95% within 15 sim min</small>
          </article>
          <article>
            <small>Current shift</small>
            <span className="stat-value">{data.currentShift}</span>
            <small style={{ letterSpacing: 0, textTransform: 'none', color: '#bdc3cb' }}>
              Shift {data.shiftIndex} of {data.numberOfShifts} · {Number(data.elapsedSeconds).toFixed(1)}s
            </small>
          </article>
        </div>
      </section>

      <section id="floor" className="floor">
        <small>02 &nbsp; / &nbsp; Live stations</small>
        <div className="row">
          <h2>Kitchen floor</h2>
          <span>Each chef only serves their assigned station queue</span>
        </div>

        <div className="grid">
          {(data.stations || []).map((st) => (
            <article key={st.station}>
              <small>{st.station} station</small>
              <h3>{st.chefName}</h3>
              <p>
                {st.activeOrderId > 0 ? `Cooking Order #${st.activeOrderId}` : 'Waiting for orders'}
              </p>
              <div>
                <span className={`state-tag ${st.state}`}>{st.state}</span>
              </div>
              <p style={{ marginTop: 12, color: '#efc681' }}>Queue size: {st.queueSize}</p>
            </article>
          ))}
        </div>

        <div className="handover-box">
          <small>Shift handover messages</small>
          {(data.handoverMessages || []).length === 0 ? (
            <p>No handover messages yet. Start a simulation to observe Day/Night chef rotation.</p>
          ) : (
            data.handoverMessages.map((msg, i) => (
              <div key={i} className="event-item">
                {msg}
              </div>
            ))
          )}
        </div>
      </section>

      <section id="activity">
        <small>03 &nbsp; / &nbsp; Bounded live log</small>
        <div className="row">
          <h2>Order &amp; chef activity</h2>
          <span>Showing latest {data.events?.length || 0} events</span>
        </div>
        <div className="event-list">
          {(data.events || []).length === 0 ? (
            <p>No events recorded yet.</p>
          ) : (
            data.events.map((ev, i) => (
              <div key={i} className="event-item">
                {ev}
              </div>
            ))
          )}
        </div>
      </section>
      <LiveTerminal open={terminalOpen} onClose={() => setTerminalOpen(false)} />
    </div>
  )
}
