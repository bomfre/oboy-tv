#pragma once

#include <stdbool.h>

typedef void (*OboyAppIconCompletion)(bool);

bool OboySupportsAlternateAppIcons(void);
bool OboyIsCurrentAlternateAppIcon(const char *name);
void OboySetAlternateAppIconName(const char *name, OboyAppIconCompletion completion);
