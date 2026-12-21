class AiUnavailableError(Exception):
    """Groq no responde o falla (se traduce a 503 AI_UNAVAILABLE)."""


class InvalidClassificationError(Exception):
    """Groq respondió algo que no cumple el catálogo (se traduce a 422)."""


class InsufficientInformationError(Exception):
    """Groq indica que el texto no permite clasificar (se traduce a 422)."""


class InvalidRecommendationError(Exception):
    """Groq no devolvió ningún paso con texto (se traduce a 422)."""
