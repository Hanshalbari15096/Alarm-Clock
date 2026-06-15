# Alarm Clock

A simple terminal-based alarm clock in Python.

## Requirements

- Python 3.x
- No external libraries needed

## Usage

```bash
python Alarm_Clock.py
```

Enter time in `HH:MM` 24-hour format when prompted.

**Examples:**
- `07:30` → 7:30 AM
- `14:00` → 2:00 PM

## How It Works

1. Prompts for alarm time
2. Checks current time every 10 seconds
3. Beeps and prints a wake-up message when time matches

## Notes

- Keep the terminal open while waiting
- Beep uses terminal bell (`\a`) — works on Linux, macOS, Windows
