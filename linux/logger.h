#pragma once

#include <QDebug>
#include <QLoggingCategory>

Q_DECLARE_LOGGING_CATEGORY(neopods)

#define LOG_INFO(msg) qCInfo(neopods) << "\033[32m" << msg << "\033[0m"
#define LOG_WARN(msg) qCWarning(neopods) << "\033[33m" << msg << "\033[0m"
#define LOG_ERROR(msg) qCCritical(neopods) << "\033[31m" << msg << "\033[0m"
#define LOG_DEBUG(msg) qCDebug(neopods) << "\033[34m" << msg << "\033[0m"
