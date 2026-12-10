"""
Script d'initialisation du modèle CNN FarmerAI.
Initialise l'architecture PlantDiseaseCNN avec des poids normalisés (Kaiming normal)
et produit le checkpoint.pt opérationnel pour permettre au microservice d'être opérationnel.
"""
import os
import torch
import torch.nn as nn
from app.model.architecture import PlantDiseaseCNN
from app.model.labels import CLASSES

def init_and_save_checkpoint(output_path="app/model/checkpoint.pt"):
    print(f"Initialisation du modèle CNN pour {len(CLASSES)} classes : {CLASSES}")
    model = PlantDiseaseCNN(num_classes=len(CLASSES))
    
    # Initialisation propre des couches
    for m in model.modules():
        if isinstance(m, nn.Conv2d):
            nn.init.kaiming_normal_(m.weight, mode='fan_out', nonlinearity='relu')
            if m.bias is not None:
                nn.init.constant_(m.bias, 0)
        elif isinstance(m, nn.Linear):
            nn.init.normal_(m.weight, 0, 0.01)
            nn.init.constant_(m.bias, 0)
            
    os.makedirs(os.path.dirname(output_path), exist_ok=True)
    torch.save(model.state_dict(), output_path)
    print(f"Checkpoint généré avec succès dans : {output_path}")

if __name__ == "__main__":
    init_and_save_checkpoint()
