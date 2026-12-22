import React, { useEffect, useRef, useState } from 'react'

const MAX_LINES = 300

export default function LiveTerminal({ open, onClose }) {
  const [lines, setLines] = useState([])
  const [connStatus, setConnStatus] = useState('reconnecting')
  const [autoScroll, setAutoScroll] = useState(true)
  const bodyRef = useRef(null)
  const autoScrollRef = useRef(true)

  useEffect(() => {
    autoScrollRef.current = autoScroll
  }, [autoScroll])

  useEffect(() => {
    if (!open) {
      setConnStatus('disconnected')
      return
    }
    setConnStatus('reconnecting')
    const es = new EventSource('/api/logs/stream')

    es.onopen = () => {
      setConnStatus('live')
    }

    es.onmessage = (event) => {
      setConnStatus('live')
      const text = event.data
      if (!text) return
      setLines((prev) => {
        const next = prev.length >= MAX_LINES ? prev.slice(prev.length - MAX_LINES + 1) : prev.slice()
        next.push(text)
        return next
      })
    }

    es.onerror = () => {
      setConnStatus(es.readyState === EventSource.CLOSED ? 'disconnected' : 'reconnecting')
    }

    return () => {
      es.close()
    }
  }, [open])

  useEffect(() => {
    const el = bodyRef.current
    if (!el || !autoScrollRef.current) return
    el.scrollTop = el.scrollHeight
  }, [lines, open])

  const handleScroll = () => {
    const el = bodyRef.current
    if (!el) return
    const distanceFromBottom = el.scrollHeight - el.scrollTop - el.clientHeight
    setAutoScroll(distanceFromBottom <= 28)
  }

  const handleClear = () => {
    setLines([])
    setAutoScroll(true)
  }

  const statusLabel =
    connStatus === 'live' ? 'LIVE' : connStatus === 'reconnecting' ? 'RECONNECTING' : 'DISCONNECTED'

  return (
    <>
      <div
        className={`terminal-backdrop${open ? ' open' : ''}`}
        aria-hidden={!open}
        onClick={onClose}
      />
      <aside
        className={`live-terminal${open ? ' open' : ''}`}
        aria-label="Live Java console"
        aria-hidden={!open}
      >
        <div className="terminal-header">
          <div className="terminal-dots" aria-hidden="true">
            <span className="dot red" />
            <span className="dot yellow" />
            <span className="dot green" />
          </div>
          <span className="terminal-title">Java console</span>
          <div className="terminal-actions">
            <span className={`terminal-status ${connStatus}`}>● {statusLabel}</span>
            <button type="button" className="terminal-btn" tabIndex={open ? 0 : -1} onClick={handleClear}>
              Clear
            </button>
            <button
              type="button"
              className="terminal-btn terminal-close-mobile"
              tabIndex={open ? 0 : -1}
              aria-label="Close terminal"
              onClick={onClose}
            >
              ×
            </button>
          </div>
        </div>
        <div className="terminal-body" ref={bodyRef} onScroll={handleScroll}>
          {lines.length === 0 ? (
            <div className="terminal-empty">Waiting for Java output…</div>
          ) : (
            lines.map((line, i) => (
              <div key={i} className="terminal-line">
                {line}
              </div>
            ))
          )}
          <span className="terminal-cursor" aria-hidden="true" />
        </div>
      </aside>
    </>
  )
}
