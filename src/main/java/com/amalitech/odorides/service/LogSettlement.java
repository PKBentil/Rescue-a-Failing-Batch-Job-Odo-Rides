package com.amalitech.odorides.service;

import com.amalitech.odorides.domain.Settlement;

record LogSettlement(Settlement settlement, TripRegister trips) {
}
