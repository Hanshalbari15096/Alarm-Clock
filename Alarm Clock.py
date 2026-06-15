import datetime
import sys
import time

def beep(times=5):
    for _ in range(times):
        sys.stdout.write("\a")
        sys.stdout.flush()
        time.sleep(0.5)

def set_alarm():
    print("---Set Alarm---")
    while True:
        try:
            alarm_input=input("Set your alarm time (HH:MM in 24-hour format):")
            alarm_time=datetime.datetime.strptime(alarm_input, "%H:%M").time()
            break
        except ValueError:
            print("Invalid format! Please use HH:MM (e.g., 14:30 for 2:30 PM).")
    print("Keep this script running. Waiting for the alarm...")
    
    while True:
        now_time=datetime.datetime.now().time()
        if (
            now_time.hour== alarm_time.hour
            and now_time.minute== alarm_time.minute
        ):
            print("\n⏰ WAKE UP! The alarm is ringing! ⏰")
            beep(5)
            break
    time.sleep(10)

if __name__ == "__main__":
    set_alarm()