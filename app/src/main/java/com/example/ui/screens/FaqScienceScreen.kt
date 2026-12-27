package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.audio.LocalAxonSound
import com.example.core.audio.SoundCue
import com.example.core.engine.LabRegistry
import com.example.core.ui.LabSurfaceCard
import com.example.core.ui.accentColor
import com.example.core.ui.icon

private data class FaqCardItem(
    val id: String,
    val title: String,
    val body: String,
    val accent: Color
)

@Composable
fun FaqScienceScreen(
    isSpanish: Boolean,
    modifier: Modifier = Modifier
) {
    val axonSound = LocalAxonSound.current
    var expandedId by remember { mutableStateOf<String?>(LabRegistry.ID_SPATIAL_N_BACK) }
    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val coral = MaterialTheme.colorScheme.error

    val generalFaqs = remember(isSpanish) {
        listOf(
            FaqCardItem(
                id = "ema",
                title = if (isSpanish) {
                    "¿Cómo se calcula mi porcentaje y por qué uso media móvil (EMA)?"
                } else {
                    "How is my percentage calculated and why use EMA?"
                },
                body = if (isSpanish) {
                    "Cada dominio normaliza tu rendimiento en una escala de 0% a 100% combinando precisión, nivel adaptativo y velocidad. Aplicamos una media móvil exponencial (EMA, α = 0.28) para evitar saltos bruscos. El Índice Global AXON pondera N-Back Espacial (20%), Corsi-Span (20%), Flanker/Stroop (15%), Speed Scan (15%), Quant-Pulse (15%) y Task-Switch (15%), normalizando solo sobre dominios jugados si aún tienes menos de 6."
                } else {
                    "Each domain normalizes your performance on a 0–100% scale blending accuracy, adaptive level, and speed. We apply an exponential moving average (EMA, α = 0.28) to prevent volatile jumps. The Global AXON Index weights Spatial N-Back (20%), Corsi-Span (20%), Flanker/Stroop (15%), Speed Scan (15%), Quant-Pulse (15%), and Task-Switch (15%), normalizing across played domains when fewer than 6 are completed."
                },
                accent = cyan
            ),
            FaqCardItem(
                id = "transfer",
                title = if (isSpanish) {
                    "¿Realmente me vuelve \"más inteligente\"? (Transferencia cercana vs. lejana)"
                } else {
                    "Will this actually make me \"smarter\"? (Near vs. Far Transfer)"
                },
                body = if (isSpanish) {
                    "No prometemos aumentos mágicos de CI. La literatura en neurociencia cognitiva distingue entre:\n\n• Transferencia cercana (Near Transfer): evidencia sólida. Mejoras reales en las habilidades ejecutivas practicadas (actualización en memoria de trabajo, atención selectiva, rapidez visual y estimación numérica).\n• Transferencia lejana (Far Transfer): evidencia limitada y en debate científico para elevar la inteligencia fluida general (Gf).\n\nAviso ético: AXON-LAB es una herramienta educativa y de entrenamiento cognitivo. No diagnostica, trata ni previene trastornos neurológicos o médicos."
                } else {
                    "We do not promise miraculous IQ gains. Cognitive neuroscience literature distinguishes between:\n\n• Near Transfer: solid evidence. Real improvements in the executive skills practiced (working memory updating, selective attention, visual speed, and numerical estimation).\n• Far Transfer: limited and actively debated evidence for raising general fluid intelligence (Gf).\n\nEthical notice: AXON-LAB is an educational cognitive training tool. It does not diagnose, treat, or prevent any neurological or medical condition."
                },
                accent = coral
            ),
            FaqCardItem(
                id = "duration",
                title = if (isSpanish) {
                    "¿Cuánto tiempo al día es óptimo?"
                } else {
                    "What is the optimal daily training time?"
                },
                body = if (isSpanish) {
                    "La constancia supera a las maratones esporádicas: 5 a 15 minutos diarios de sesiones enfocadas (60–90 s por módulo) permiten trabajar cerca del umbral de desafío (~80% de precisión) sin fatiga cognitiva excesiva. El descanso adecuado (sueño consolidado) y el ejercicio aeróbico regular siguen siendo los pilares con mayor respaldo científico para la salud cerebral a largo plazo."
                } else {
                    "Consistency beats occasional marathons: 5 to 15 focused minutes per day (60–90 s per module) keeps you near the optimal challenge threshold (~80% accuracy) without excessive mental fatigue. Restorative sleep and regular aerobic exercise remain the strongest evidence-backed pillars for long-term brain health."
                },
                accent = emerald
            ),
            FaqCardItem(
                id = "ezdiffusion",
                title = if (isSpanish) {
                    "¿Qué mide EZ-Diffusion (v, a, Tₑᵣ) en la Bóveda?"
                } else {
                    "What does EZ-Diffusion (v, a, Tₑᵣ) measure in the Vault?"
                },
                body = if (isSpanish) {
                    "El modelo EZ-Diffusion (Wagenmakers et al., 2007) descompone precisión y latencia de respuestas binarias 2AFC (Flanker/Stroop, Task-Switch, Speed Scan) en tres parámetros: velocidad de deriva v (eficiencia de evidencia), separación de umbrales a (cautela velocidad-precisión) y tiempo no-decisional Tₑᵣ (codificación sensorial + respuesta motora en ms). Exige n≥10 ensayos válidos y aplica corrección de borde 1/(2N) en 0% y 100%."
                } else {
                    "The EZ-Diffusion model (Wagenmakers et al., 2007) decomposes binary 2AFC accuracy and correct-trial RT moments (Flanker/Stroop, Task-Switch, Speed Scan) into drift rate v (evidence efficiency), boundary separation a (speed-accuracy caution), and non-decision time Tₑᵣ (encoding + motor execution in ms). It requires n≥10 trials and applies 1/(2N) edge correction at 0% and 100%."
                },
                accent = amber
            )
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = if (isSpanish) "FAQ Científica" else "Science FAQ",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isSpanish) {
                            "Transparencia metodológica, sustratos neurales y límites de la evidencia."
                        } else {
                            "Methodological transparency, neural substrates, and limits of evidence."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Text(
                    text = if (isSpanish) "FICHAS POR PROTOCOLO" else "PROTOCOL BRIEFINGS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            itemsIndexed(LabRegistry.modules, key = { _, m -> m.id }) { _, module ->
                val isExpanded = expandedId == module.id
                val accent = module.domain.accentColor()
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .testTag("faq_module_${module.id}")
                        .clickable {
                            axonSound?.play(if (isExpanded) SoundCue.TOGGLE_OFF else SoundCue.TOGGLE_ON)
                            expandedId = if (isExpanded) null else module.id
                        },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                    border = BorderStroke(
                        1.dp,
                        if (isExpanded) accent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = module.domain.icon(),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = module.name.resolve(isSpanish),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = module.domain.title(isSpanish),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(
                                modifier = Modifier.padding(top = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BriefingField(
                                    label = if (isSpanish) "FUNCIÓN COGNITIVA" else "COGNITIVE FUNCTION",
                                    value = module.cognitiveFunction.resolve(isSpanish),
                                    accent = accent
                                )
                                BriefingField(
                                    label = if (isSpanish) "SUSTRATO CEREBRAL" else "NEURAL SUBSTRATE",
                                    value = module.neuralSubstrate.resolve(isSpanish),
                                    accent = accent
                                )
                                BriefingField(
                                    label = if (isSpanish) "NIVEL DE EVIDENCIA" else "EVIDENCE LEVEL",
                                    value = module.evidenceLevel.resolve(isSpanish),
                                    accent = accent
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = if (isSpanish) "PREGUNTAS CLAVE" else "KEY QUESTIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            itemsIndexed(generalFaqs, key = { _, q -> q.id }) { _, faq ->
                val isExpanded = expandedId == faq.id
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .testTag("faq_item_${faq.id}")
                        .clickable {
                            axonSound?.play(if (isExpanded) SoundCue.TOGGLE_OFF else SoundCue.TOGGLE_ON)
                            expandedId = if (isExpanded) null else faq.id
                        },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                    border = BorderStroke(
                        1.dp,
                        if (isExpanded) faq.accent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = faq.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f).padding(end = 10.dp)
                            )
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = faq.accent
                            )
                        }
                        AnimatedVisibility(visible = isExpanded) {
                            Text(
                                text = faq.body,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 12.dp)
                            )
                        }
                    }
                }
            }

            item {
                LabSurfaceCard(
                    borderColor = amber.copy(alpha = 0.45f),
                    backgroundColor = amber.copy(alpha = 0.08f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = amber
                        )
                        Text(
                            text = if (isSpanish) {
                                "100% offline-first • Sin diagnósticos clínicos • Sin seguimiento ni publicidad."
                            } else {
                                "100% offline-first • Not a clinical device • Zero tracking or ads."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun BriefingField(label: String, value: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = accent)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}
