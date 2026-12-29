package com.simohypers.limusic.ui.icon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

// Lyrics translation, with the pictures desktop has for it: two HugeIcons (MIT), and the services' own
// logos, from Simple Icons (CC0) and Wikimedia Commons (public domain). The marks belong to their
// makers. Google Translate's and Gemini's come in their colours and are drawn untinted.

private fun box(
    name: String,
    side: Float = 24f,
) = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = side, viewportHeight = side)

private fun ImageVector.Builder.lines(
    path: String,
    color: Color = Color.Black,
    width: Float = 2f,
) = addPath(
    pathData = addPathNodes(path),
    stroke = SolidColor(color),
    strokeLineWidth = width,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
)

val LimusicIcons.Translate: ImageVector by lazy { box("Translate").lines(TRANSLATE).build() }

val LimusicIcons.ServerStack: ImageVector by lazy { box("ServerStack").lines(SERVER).build() }

val LimusicIcons.OpenAi: ImageVector by lazy { box("OpenAi").addPath(addPathNodes(OPENAI), fill = SolidColor(Color.Black)).build() }

val LimusicIcons.OpenRouter: ImageVector by lazy { box("OpenRouter").addPath(addPathNodes(OPENROUTER), fill = SolidColor(Color.Black)).build() }

val LimusicIcons.Gemini: ImageVector by lazy {
    box("Gemini")
        .addPath(
            pathData = addPathNodes(GEMINI),
            fill =
                Brush.linearGradient(
                    0f to Color(0xFF4285F4),
                    0.55f to Color(0xFF9B72CB),
                    1f to Color(0xFFD96570),
                    start = Offset(2f, 20f),
                    end = Offset(21f, 5f),
                ),
        ).build()
}

val LimusicIcons.GoogleTranslate: ImageVector by lazy {
    val blue = Color(0xFF3186FF)
    box("GoogleTranslate", side = 60f)
        .group(translationX = -2f, translationY = -2f) {
            addPath(
                pathData = addPathNodes(SHEET_BACK),
                fill = Brush.linearGradient(listOf(Color(0xFF9FD3FF), Color(0xFFBBE2FF)), start = Offset(36.7f, 15.4f), end = Offset(44.9f, 37.7f)),
            )
            lines(SHEET_LETTER, Color(0xFF336EF3), 3.15f)
            // Its light is an ellipse, which a brush can't be: a circle, stretched with the sheet it is on.
            group(scaleY = 1.8f, translationY = -38.4f) {
                val sheet = addPathNodes(SHEET_FRONT)
                addPath(sheet, fill = SolidColor(blue))
                addPath(
                    sheet,
                    fill =
                        Brush.radialGradient(
                            0f to Color(0xFFB3AAFF),
                            0.23f to Color(0xFF99A3FF),
                            0.47f to Color(0xFF7399FF),
                            0.7f to Color(0xFF4B8DFF),
                            0.94f to blue,
                            center = Offset(44f, 48f),
                            radius = 31f,
                        ),
                )
                addPath(
                    sheet,
                    fill =
                        Brush.horizontalGradient(
                            0.55f to blue,
                            0.75f to blue.copy(alpha = 0.55f),
                            1f to blue.copy(alpha = 0f),
                            startX = 2.5f,
                            endX = 40.6f,
                        ),
                )
            }
            addPath(addPathNodes(SHEET_G), fill = SolidColor(Color.White))
        }.build()
}

private const val TRANSLATE =
    "M5 5.82759H7.7M11 5.82759H9.5M7.7 5.82759H9.5M7.7 5.82759V5M9.5 5.82759C9.18351 6.95937 8.52075 8.02923 " +
        "7.76429 8.96946M5.83571 11C6.44723 10.4377 7.13788 9.74802 7.76429 8.96946M7.76429 8.96946C7.37857 8.51724 " +
        "6.83857 7.78558 6.68429 7.45455M7.76429 8.96946L8.92143 10.1724 M13.5 19L14.3333 17M18.5 19L17.6667 " +
        "17M14.3333 17L16 13L17.6667 17M14.3333 17H17.6667 M14 10V8C14 5.17157 14 3.75736 13.1213 2.87868C12.2426 2 " +
        "10.8284 2 8 2C5.17157 2 3.75736 2 2.87868 2.87868C2 3.75736 2 5.17157 2 8C2 10.8284 2 12.2426 2.87868 " +
        "13.1213C3.75736 14 5.17157 14 8 14H10 M10 16C10 13.1716 10 11.7574 10.8787 10.8787C11.7574 10 13.1716 10 16 " +
        "10C18.8284 10 20.2426 10 21.1213 10.8787C22 11.7574 22 13.1716 22 16C22 18.8284 22 20.2426 21.1213 " +
        "21.1213C20.2426 22 18.8284 22 16 22C13.1716 22 11.7574 22 10.8787 21.1213C10 20.2426 10 18.8284 10 16Z M4 " +
        "16.5C4 17.9045 4 18.6067 4.33706 19.1111C4.48298 19.3295 4.67048 19.517 4.88886 19.6629C5.39331 20 6.09554 20 " +
        "7.5 20 M20 7.5C20 6.09554 20 5.39331 19.6629 4.88886C19.517 4.67048 19.3295 4.48298 19.1111 4.33706C18.6067 4 " +
        "17.9045 4 16.5 4"

private const val SERVER =
    "M19 4H5C4.06812 4 3.60218 4 3.23463 4.15224C2.74458 4.35523 2.35523 4.74458 2.15224 5.23463C2 5.60218 2 " +
        "6.06812 2 7C2 7.93188 2 8.39782 2.15224 8.76537C2.35523 9.25542 2.74458 9.64477 3.23463 9.84776C3.60218 10 " +
        "4.06812 10 5 10H19C19.9319 10 20.3978 10 20.7654 9.84776C21.2554 9.64477 21.6448 9.25542 21.8478 8.76537C22 " +
        "8.39782 22 7.93188 22 7C22 6.06812 22 5.60218 21.8478 5.23463C21.6448 4.74458 21.2554 4.35523 20.7654 " +
        "4.15224C20.3978 4 19.9319 4 19 4Z M19 14H5C4.06812 14 3.60218 14 3.23463 14.1522C2.74458 14.3552 2.35523 " +
        "14.7446 2.15224 15.2346C2 15.6022 2 16.0681 2 17C2 17.9319 2 18.3978 2.15224 18.7654C2.35523 19.2554 2.74458 " +
        "19.6448 3.23463 19.8478C3.60218 20 4.06812 20 5 20H19C19.9319 20 20.3978 20 20.7654 19.8478C21.2554 19.6448 " +
        "21.6448 19.2554 21.8478 18.7654C22 18.3978 22 17.9319 22 17C22 16.0681 22 15.6022 21.8478 15.2346C21.6448 " +
        "14.7446 21.2554 14.3552 20.7654 14.1522C20.3978 14 19.9319 14 19 14Z M6.125 7H6M6.25 7C6.25 7.13807 6.13807 " +
        "7.25 6 7.25C5.86193 7.25 5.75 7.13807 5.75 7C5.75 6.86193 5.86193 6.75 6 6.75C6.13807 6.75 6.25 6.86193 6.25 " +
        "7Z M10.125 7H10M10.25 7C10.25 7.13807 10.1381 7.25 10 7.25C9.86193 7.25 9.75 7.13807 9.75 7C9.75 6.86193 " +
        "9.86193 6.75 10 6.75C10.1381 6.75 10.25 6.86193 10.25 7Z M6.125 17H6M6.25 17C6.25 17.1381 6.13807 17.25 6 " +
        "17.25C5.86193 17.25 5.75 17.1381 5.75 17C5.75 16.8619 5.86193 16.75 6 16.75C6.13807 16.75 6.25 16.8619 6.25 " +
        "17Z M10.125 17H10M10.25 17C10.25 17.1381 10.1381 17.25 10 17.25C9.86193 17.25 9.75 17.1381 9.75 17C9.75 " +
        "16.8619 9.86193 16.75 10 16.75C10.1381 16.75 10.25 16.8619 10.25 17Z"

private const val SHEET_BACK =
    "M32.1 15.4 H53.7 C57.9 15.4 61.3 18.8 61.3 23 V47.7 C61.3 51.9 57.9 55.3 53.7 55.3 H37.3 C33 55.3 29.7 51.9 " +
        "29.7 47.7 V20 Z"

private const val SHEET_LETTER =
    "M46.3 25.2 V28.7 M35.5 28.9 H55.2 M39.6 29.2 C41.7 35.9 46 40.2 53.4 43.1 M51.6 29.2 C49.6 35.7 45.3 40.2 " +
        "38.3 43"

private const val SHEET_FRONT =
    "M10 26.167 H26.4 C29.4 26.167 31.3 27.167 32.1 28.833 L40.55 47.456 Q41 48.444 39.17 48.444 H10 C5.8 48.444 " +
        "2.5 46.556 2.5 44.222 V30.389 C2.5 28.056 5.8 26.167 10 26.167 Z"

private const val SHEET_G =
    "M20.2 18.8 C22.7 18.8 25 19.7 26.7 21.3 L24.4 23.7 C23.3 22.7 21.8 22.1 20.2 22.1 C16.5 22.1 13.6 25 13.6 " +
        "28.7 C13.6 32.4 16.5 35.3 20.2 35.3 C23.5 35.3 25.6 33.3 26 30.7 H20.1 V27.4 H29.2 C29.3 28 29.4 28.7 29.4 " +
        "29.4 C29.4 34.8 25.6 38.5 20.2 38.5 C14.8 38.5 10.4 34.1 10.4 28.7 C10.4 23.3 14.8 18.8 20.2 18.8Z"

private const val GEMINI =
    "M11.04 19.32Q12 21.51 12 24q0-2.49.93-4.68.96-2.19 2.58-3.81t3.81-2.55Q21.51 12 24 12q-2.49 0-4.68-.93a12.3 " +
        "12.3 0 0 1-3.81-2.58 12.3 12.3 0 0 1-2.58-3.81Q12 2.49 12 0q0 2.49-.96 4.68-.93 2.19-2.55 3.81a12.3 12.3 0 0 " +
        "1-3.81 2.58Q2.49 12 0 12q2.49 0 4.68.96 2.19.93 3.81 2.55t2.55 3.81"

private const val OPENROUTER =
    "M16.778 1.844v1.919q-.569-.026-1.138-.032-.708-.008-1.415.037c-1.93.126-4.023.728-6.149 2.237-2.911 " +
        "2.066-2.731 1.95-4.14 2.75-.396.223-1.342.574-2.185.798-.841.225-1.753.333-1.751.333v4.229s.768.108 " +
        "1.61.333c.842.224 1.789.575 2.185.799 1.41.798 1.228.683 4.14 2.75 2.126 1.509 4.22 2.11 6.148 2.236.88.058 " +
        "1.716.041 " +
        "2.555.005v1.918l7.222-4.168-7.222-4.17v2.176c-.86.038-1.611.065-2.278.021-1.364-.09-2.417-.357-3.979-1.465-2.244-1.593-2.866-2.027-3.68-2.508.889-.518 " +
        "1.449-.906 3.822-2.59 1.56-1.109 2.614-1.377 3.978-1.466.667-.044 1.418-.017 2.278.02v2.176L24 6.014Z"

private const val OPENAI =
    "M22.2819 9.8211a5.9847 5.9847 0 0 0-.5157-4.9108 6.0462 6.0462 0 0 0-6.5098-2.9A6.0651 6.0651 0 0 0 4.9807 " +
        "4.1818a5.9847 5.9847 0 0 0-3.9977 2.9 6.0462 6.0462 0 0 0 .7427 7.0966 5.98 5.98 0 0 0 .511 4.9107 6.051 " +
        "6.051 0 0 0 6.5146 2.9001A5.9847 5.9847 0 0 0 13.2599 24a6.0557 6.0557 0 0 0 5.7718-4.2058 5.9894 5.9894 0 0 " +
        "0 3.9977-2.9001 6.0557 6.0557 0 0 0-.7475-7.0729zm-9.022 12.6081a4.4755 4.4755 0 0 " +
        "1-2.8764-1.0408l.1419-.0804 4.7783-2.7582a.7948.7948 0 0 0 .3927-.6813v-6.7369l2.02 1.1686a.071.071 0 0 1 " +
        ".038.052v5.5826a4.504 4.504 0 0 1-4.4945 4.4944zm-9.6607-4.1254a4.4708 4.4708 0 0 1-.5346-3.0137l.142.0852 " +
        "4.783 2.7582a.7712.7712 0 0 0 .7806 0l5.8428-3.3685v2.3324a.0804.0804 0 0 1-.0332.0615L9.74 19.9502a4.4992 " +
        "4.4992 0 0 1-6.1408-1.6464zM2.3408 7.8956a4.485 4.485 0 0 1 2.3655-1.9728V11.6a.7664.7664 0 0 0 " +
        ".3879.6765l5.8144 3.3543-2.0201 1.1685a.0757.0757 0 0 1-.071 0l-4.8303-2.7865A4.504 4.504 0 0 1 2.3408 " +
        "7.872zm16.5963 3.8558L13.1038 8.364 15.1192 7.2a.0757.0757 0 0 1 .071 0l4.8303 2.7913a4.4944 4.4944 0 0 " +
        "1-.6765 8.1042v-5.6772a.79.79 0 0 0-.407-.667zm2.0107-3.0231l-.142-.0852-4.7735-2.7818a.7759.7759 0 0 0-.7854 " +
        "0L9.409 9.2297V6.8974a.0662.0662 0 0 1 .0284-.0615l4.8303-2.7866a4.4992 4.4992 0 0 1 6.6802 4.66zM8.3065 " +
        "12.863l-2.02-1.1638a.0804.0804 0 0 1-.038-.0567V6.0742a4.4992 4.4992 0 0 1 7.3757-3.4537l-.142.0805L8.704 " +
        "5.459a.7948.7948 0 0 0-.3927.6813zm1.0976-2.3654l2.602-1.4998 2.6069 1.4998v2.9994l-2.5974 " +
        "1.4997-2.6067-1.4997Z"
